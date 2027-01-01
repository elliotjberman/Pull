"""Behavior tests for the studio switch and the live lease it shares with tools/with-pull-live."""
import http.client
import json
import os
from pathlib import Path
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import time
import unittest

TOOLS = Path(__file__).resolve().parent
TAKE_LOCK_LIKE_AN_OLDER_CHECKOUT = (
    ["lockf", "-s", "-t", "0"] if sys.platform == "darwin" else ["flock", "-n"])


# Stand-ins for the macOS commands, so the tests decide whether the screen is locked and who has the Push.
FAKE_COMMANDS = {
    "ioreg": """case "$*" in
*"Ableton Push 2"*)
    printf '| "UsbExclusiveOwner" = "pid 2, MIDIServer"\\n'
    [ -f "$HOME/live-open" ] && owner=Push2DisplayProc || owner=BitwigStudio
    printf '| | "UsbExclusiveOwner" = "pid 3, %s"\\n' "$owner" ;;
*)
    [ -f "$HOME/screen-locked" ] && locked=true || locked=false
    printf '<key>IOConsoleLocked</key>\\n<%s/>\\n' "$locked" ;;
esac
""",
    "caffeinate": 'echo "$@" >> "$HOME/kept-awake"\n',
}


def eventually(check, seconds=8):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        result = check()
        if result:
            return result
        time.sleep(0.05)
    raise AssertionError("condition was not reached in time")


class StudioTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.locks = self.root / "locks"
        with socket.socket() as probe, socket.socket() as short_probe:
            probe.bind(("127.0.0.1", 0))
            short_probe.bind(("127.0.0.1", 0))
            self.port, self.short_port = probe.getsockname()[1], short_probe.getsockname()[1]
        self.env = {key: value for key, value in os.environ.items()
                    if not key.startswith("PULL_LIVE") and key not in ("CLAUDE_CODE_SESSION_ID", "CODEX_THREAD_ID")}
        self.env.update(PULL_LIVE_LOCK_DIR=str(self.locks), STUDIO_PORT=str(self.port),
                        STUDIO_SHORT_PORT=str(self.short_port), HOME=str(self.root),
                        PATH=f"{self.root / 'bin'}:{os.environ['PATH']}")
        (self.root / "bin").mkdir()
        for name, script in FAKE_COMMANDS.items():
            (self.root / "bin" / name).write_text(f"#!/bin/sh\n{script}")
            (self.root / "bin" / name).chmod(0o755)
        self.processes = []

    def tearDown(self):
        self.studio("out")
        for process in self.processes:
            if process.poll() is None:
                process.terminate()
            process.wait()
            process.stderr.close()
        eventually(self.lock_is_free)
        shutil.rmtree(self.root, ignore_errors=True)

    def studio(self, *arguments):
        output = subprocess.run([str(TOOLS / "studio"), "--json", *arguments], env=self.env, check=True,
                                capture_output=True, text=True).stdout
        return json.loads(output)

    def agent(self, name, *options):
        """Start an agent that keeps the lease until its release file appears."""
        command = 'touch "$1.has"; while [ ! -f "$1.release" ]; do sleep 0.05; done'
        process = subprocess.Popen(
            [str(TOOLS / "with-pull-live"), "--owner", name, *options, "--", "sh", "-c", command, "sh", str(self.root / name)],
            env=self.env, stderr=subprocess.PIPE, text=True)
        self.processes.append(process)
        return process

    def as_session(self, session, *arguments, **options):
        """Run a studio command the way one Codex session would."""
        return subprocess.Popen([str(TOOLS / "studio"), *arguments], env={**self.env, "CODEX_THREAD_ID": session},
                                stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, **options)

    def finish(self, process, status=0):
        output, errors = process.communicate(timeout=15)
        self.assertEqual(status, process.returncode, errors)
        return output

    def waiting(self):
        return [entry["doing"] for entry in self.studio()["waiting"]]

    def lock_screen(self):
        (self.root / "screen-locked").touch()

    def unlock_screen(self):
        (self.root / "screen-locked").unlink()

    def open_live(self):
        (self.root / "live-open").touch()

    def quit_live(self):
        (self.root / "live-open").unlink()

    def has_lease(self, name):
        return (self.root / f"{name}.has").exists()

    def release(self, name):
        (self.root / f"{name}.release").touch()

    def lock_is_free(self):
        self.locks.mkdir(exist_ok=True)
        return subprocess.run([*TAKE_LOCK_LIKE_AN_OLDER_CHECKOUT, str(self.locks / "live.lock"), "true"]).returncode == 0

    def test_agents_take_turns_in_order_while_elliot_is_out(self):
        self.agent("first")
        eventually(lambda: self.has_lease("first"))
        self.agent("second", "--wait")
        eventually(lambda: self.waiting() == ["second"])
        time.sleep(1.1)
        self.agent("third", "--wait")
        eventually(lambda: self.waiting() == ["second", "third"])
        self.assertEqual("first", self.studio()["agent"]["doing"])

        self.release("first")
        eventually(lambda: self.has_lease("second"))
        self.assertFalse(self.has_lease("third"))
        self.release("second")
        eventually(lambda: self.has_lease("third"))
        self.assertEqual([], self.waiting())

    def test_flipping_in_keeps_agents_out_until_flipping_out(self):
        self.assertTrue(self.studio("in")["protected"])
        self.assertFalse(self.lock_is_free(), "an older checkout could still take the lease")

        refused = self.agent("impatient")
        self.assertEqual(75, refused.wait(timeout=5))
        self.assertIn("Elliot is in the studio", refused.stderr.read())
        self.agent("patient", "--wait")
        eventually(lambda: self.waiting() == ["patient"])
        time.sleep(1)
        self.assertFalse(self.has_lease("patient"))

        self.studio("out")
        eventually(lambda: self.has_lease("patient"))

    def test_flipping_in_lets_the_current_agent_finish_and_blocks_the_next(self):
        self.agent("busy")
        eventually(lambda: self.has_lease("busy"))
        self.agent("next", "--wait")
        eventually(self.waiting)

        current = self.studio("in")
        self.assertEqual("busy", current["agent"]["doing"])
        self.assertFalse(current["protected"])
        self.release("busy")
        eventually(lambda: self.studio()["protected"])
        self.assertFalse(self.has_lease("next"))

    def test_a_realtime_assistant_borrows_the_lease(self):
        self.studio("in")
        self.agent("patient", "--wait")
        eventually(self.waiting)
        self.agent("assistant", "--realtime-assistant")
        eventually(lambda: self.has_lease("assistant"))
        self.assertTrue(self.studio()["agent"]["realtime_assistant"])
        self.release("assistant")
        eventually(lambda: self.studio()["protected"])
        self.assertFalse(self.has_lease("patient"))

    def test_sessions_are_named_and_linked_to_their_app(self):
        (self.root / ".claude/sessions").mkdir(parents=True)
        (self.root / ".claude/sessions/1.json").write_text(json.dumps(
            {"sessionId": "claude-1", "hostSessionId": "local_1", "name": "Clip animation"}))
        (self.root / ".codex").mkdir()
        (self.root / ".codex/session_index.jsonl").write_text(json.dumps(
            {"id": "thread-1", "thread_name": "Pool Live"}) + "\n")
        self.studio("in")
        for variable, session in (("CLAUDE_CODE_SESSION_ID", "claude-1"), ("CODEX_THREAD_ID", "thread-1")):
            self.processes.append(subprocess.Popen(
                [str(TOOLS / "with-pull-live"), "--wait", "--owner", session, "--", "true"],
                env={**self.env, variable: session}, stderr=subprocess.PIPE))
        eventually(lambda: len(self.waiting()) == 2)
        self.assertEqual({("Clip animation", "claude://claude.ai/epitaxy/local_1"), ("Pool Live", "codex://threads/thread-1")},
                         {(entry["session"], entry["link"]) for entry in self.studio()["waiting"]})

    def test_a_session_keeps_bitwig_across_commands_until_it_is_done(self):
        self.assertIn("Bitwig is yours", self.finish(self.as_session("a", "use", "first check")))
        self.assertEqual("first check", self.studio()["agent"]["doing"])
        # Tools that require the live lease work inside "use", without waiting again.
        self.finish(self.as_session("a", "use", "first check", "--", str(TOOLS / "require-pull-live")))
        self.assertEqual("first check", self.studio()["agent"]["doing"])

        other = self.as_session("b", "use", "second check")
        eventually(lambda: self.waiting() == ["second check"])
        self.assertEqual("first check", self.studio()["agent"]["doing"])
        self.finish(self.as_session("a", "done"))
        self.finish(other)
        self.assertEqual("second check", self.studio()["agent"]["doing"])
        self.finish(self.as_session("b", "done"))
        self.assertIsNone(self.studio()["agent"])

    def test_a_command_run_with_use_gives_bitwig_back_when_it_ends(self):
        self.finish(self.as_session("a", "use", "one command", "--", "sh", "-c", "exit 7"), status=7)
        self.assertIsNone(self.studio()["agent"])

    def test_a_session_can_leave_the_line(self):
        self.studio("in")
        for stop in (lambda waiting: self.finish(self.as_session("a", "done")), lambda waiting: waiting.terminate()):
            waiting = self.as_session("a", "use", "check")
            eventually(lambda: self.waiting() == ["check"])
            stop(waiting)
            self.assertNotEqual(0, waiting.wait(timeout=10))
            waiting.communicate()
            eventually(lambda: self.waiting() == [])

    def test_the_line_pauses_and_keeps_its_order_while_the_screen_is_locked(self):
        self.lock_screen()
        for name in ("first", "second"):
            self.agent(name, "--wait")
            eventually(lambda: name in self.waiting())
        self.assertEqual(75, self.agent("impatient").wait(timeout=5))
        time.sleep(1.5)
        self.assertEqual(["first", "second"], self.waiting())
        self.assertTrue(self.studio()["screen_locked"])
        self.unlock_screen()
        eventually(lambda: self.has_lease("first"))
        self.assertFalse(self.has_lease("second"))
        self.release("first")
        eventually(lambda: self.has_lease("second"))

    def test_a_realtime_assistant_does_not_wait_for_the_screen(self):
        self.lock_screen()
        self.agent("assistant", "--realtime-assistant")
        eventually(lambda: self.has_lease("assistant"))

    def test_a_turn_that_needs_the_push_waits_for_it_without_holding_up_others(self):
        self.open_live()
        refused = self.agent("impatient", "--push")
        self.assertEqual(75, refused.wait(timeout=5))
        self.assertIn("Another app has the Push", refused.stderr.read())

        self.agent("push test", "--wait", "--push")
        eventually(lambda: self.waiting() == ["push test"])
        self.assertEqual("Ableton Live", self.studio()["push_blocked_by"])
        time.sleep(1.1)
        self.agent("export", "--wait")
        eventually(lambda: self.has_lease("export"))
        self.agent("next export", "--wait")
        eventually(lambda: self.waiting() == ["push test", "next export"])

        self.quit_live()
        self.assertEqual("", self.studio()["push_blocked_by"])
        self.release("export")
        eventually(lambda: self.has_lease("push test"))
        self.assertFalse(self.has_lease("next export"))

    def test_a_session_waiting_for_the_push_is_told_why(self):
        self.open_live()
        waiting = self.as_session("a", "use", "--push", "check")
        eventually(lambda: self.waiting() == ["check"])
        self.quit_live()
        output = self.finish(waiting)
        self.assertIn("Ableton Live has the Push", output)
        self.assertIn("Bitwig is yours", output)
        self.finish(self.as_session("a", "done"))

    def test_a_session_keeps_its_turn_when_the_screen_locks(self):
        self.env["STUDIO_HOLD_SECONDS"] = "2"
        self.finish(self.as_session("a", "use", "check"))
        self.lock_screen()
        resumed = self.as_session("a", "use", "check")
        time.sleep(4)
        self.assertIsNone(resumed.poll())
        self.assertEqual("check", self.studio()["agent"]["doing"])
        self.unlock_screen()
        self.assertIn("already yours", self.finish(resumed))
        eventually(lambda: self.studio()["agent"] is None)

    def test_the_screen_stays_on_until_the_turn_ends(self):
        holder = self.agent("holder")
        eventually(lambda: self.has_lease("holder"))
        kept_awake = eventually(lambda: (self.root / "kept-awake").exists() and (self.root / "kept-awake").read_text())
        self.assertEqual(f"-d -w {holder.pid}", kept_awake.strip())

    def test_ctrl_c_ends_a_hold_for_the_next_in_line(self):
        holder = self.agent("holder")
        eventually(lambda: self.has_lease("holder"))
        self.agent("next", "--wait")
        eventually(lambda: self.waiting() == ["next"])
        holder.send_signal(signal.SIGINT)
        eventually(lambda: self.has_lease("next"))
        self.assertEqual(130, holder.wait(timeout=5))

    def test_a_dead_waiter_does_not_block_the_queue(self):
        self.agent("holder")
        eventually(lambda: self.has_lease("holder"))
        dead = self.agent("dead", "--wait")
        eventually(self.waiting)
        dead.kill()
        dead.wait()
        self.agent("next", "--wait")
        eventually(lambda: self.waiting() == ["next"])
        self.release("holder")
        eventually(lambda: self.has_lease("next"))

    def test_status_restores_protection_after_a_restart(self):
        self.locks.mkdir()
        (self.locks / "studio").write_text("mode=in\n")
        self.assertTrue(self.lock_is_free())
        self.assertTrue(self.studio()["protected"])

    def test_page_flips_the_switch_but_other_sites_cannot(self):
        server = subprocess.Popen([str(TOOLS / "studio"), "serve"], env=self.env, stderr=subprocess.PIPE, text=True)
        self.processes.append(server)

        def request(method, path, port=self.port, **headers):
            connection = http.client.HTTPConnection("127.0.0.1", port, timeout=10)
            try:
                connection.request(method, path, headers=headers)
                response = connection.getresponse()
                return response.status, response.read()
            finally:
                connection.close()

        def is_up():
            try:
                return request("GET", "/api/state")[0] == 200
            except OSError:
                return False

        eventually(is_up)
        self.assertIn(b"In the studio", request("GET", "/")[1])
        self.assertEqual(403, request("POST", "/api/in")[0])
        self.assertEqual(403, request("POST", "/api/in", Origin="https://example.com")[0])
        self.assertEqual(403, request("GET", "/api/state", Host="example.com")[0])
        self.assertEqual("out", self.studio()["mode"])
        if sys.platform == "darwin":
            self.assertEqual(200, request("GET", "/", port=self.short_port)[0])
            self.assertEqual(403, request("GET", "/", port=self.short_port, Host="example.com")[0])

        host = f"studio.localhost:{self.port}"
        origin = f"http://{host}"
        self.assertEqual(403, request("POST", "/api/in", Origin=origin)[0])
        status, body = request("POST", "/api/in", Host=host, Origin=origin)
        self.assertEqual((200, "in"), (status, json.loads(body)["mode"]))
        self.assertTrue(self.studio()["protected"])
        request("POST", "/api/out", Host=host, Origin=origin)
        self.assertEqual("out", self.studio()["mode"])


if __name__ == "__main__":
    unittest.main()

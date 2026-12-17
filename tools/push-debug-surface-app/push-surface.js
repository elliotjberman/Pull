(() => {
    "use strict";

    const SVG_NS = "http://www.w3.org/2000/svg";
    const XLINK_NS = "http://www.w3.org/1999/xlink";
    const controlsRoot = document.querySelector("#surface-controls");
    const controlsByAddress = new Map();
    const demoDisplay = document.querySelector("#demo-display");
    const controlName = document.querySelector("#control-name");
    const controlAddress = document.querySelector("#control-address");
    const controlLight = document.querySelector("#control-light");
    const status = document.querySelector("#event-status");
    const displayImage = PushHardware.mountScreen(document.querySelector("#display"));
    const pressureSlider = document.querySelector("#pressure-slider");
    const pressureValue = document.querySelector("#pressure-value");
    const pressureTarget = document.querySelector("#pressure-target");
    const activePointers = new Map();
    const activeInjectedEdges = new Map();
    const pendingRelative = new Map();
    const touchedControls = new Set();
    const liveState = {
        pressed: new Set(),
        displayRevision: -1,
        eventSequence: -1,
        inputSession: "",
        inputStatusRequest: "",
        lastInputAt: -Infinity,
        displayGeneration: 0,
        displayLoadActive: false,
        displayObjectUrl: "",
        pendingDisplay: null,
        stateFetchActive: false,
        stateFetchPending: false
    };
    let inspectedControl = null;
    let activeEncoderDrag = null;
    let activeTouchStripPointer = null;
    let pendingTouchStripValue = null;
    let touchStripTimer = null;
    let inputRequestChain = Promise.resolve();
    let selectedPressurePad = 1;
    let pressureTimer = null;
    let pendingPressure = 0;
    let relativeFrame = null;

    // Proportions from Ableton's Push 2 overview, normalized to a 200 × 161.2 face.
    // https://ableton-production.imgix.net/live-manual/12/Push2Overview.png
    const grid = Object.freeze({
        x: 36.5,
        y: 63.75,
        columns: 8,
        rows: 8,
        cellWidth: PushHardware.BUTTON_WIDTH,
        cellHeight: 10.25,
        columnGap: PushHardware.COLUMN_PITCH - PushHardware.BUTTON_WIDTH,
        rowGap: 1.375
    });
    const stripSteps = 32;
    const gridColumnX = column => grid.x + column * (grid.cellWidth + grid.columnGap);
    const gridRowY = row => grid.y + row * (grid.cellHeight + grid.rowGap);

    // Rounded outside corners and square seams on each bank of keys, clockwise from top left.
    const top = [0.5, 0.5, 0, 0];
    const middle = [0, 0, 0, 0];
    const bottom = [0, 0, 0.5, 0.5];
    const left = [0.5, 0, 0, 0.5];
    const right = [0, 0.5, 0.5, 0];
    const buttons = [
        ["PLAY", "Play", 3.25, 145, 10.5, 10.375],
        ["RECORD", "Record", 3.25, 134.5, 10.5, 9.25, bottom],
        ["AUTOMATION", "Automate", 3.25, 125.375, 10.5, 8.875, middle],
        ["FIXED_LENGTH", "Fixed length", 3.25, 116, 10.5, 9.125, top],
        ["NEW", "New", 3.25, 104.75, 10.5, 10, bottom],
        ["DUPLICATE", "Duplicate", 3.25, 94.375, 10.5, 10.125, top],
        ["QUANTIZE", "Quantize", 3.25, 83.25, 10.5, 9.875, bottom],
        ["DOUBLE", "Double loop", 3.25, 73.5, 10.5, 9.5, middle],
        ["CONVERT", "Convert", 3.25, 63.75, 10.5, 9.5, top],
        ["UNDO", "Undo", 3.25, 37.5, 10.5, 10, bottom],
        ["DELETE", "Delete", 3.25, 27.25, 10.5, 10, top],
        ["TAP_TEMPO", "Tap Tempo", 3.25, 15.25, 13.75, 6, left],
        ["METRONOME", "Metronome", 17.25, 15.25, 13.75, 6, right],
        ["MUTE", "Mute", 3.25, 53.5, 9.25, 6, left],
        ["SOLO", "Solo", 12.75, 53.5, 8.75, 6, middle],
        ["STOP_CLIP", "Stop clip", 21.75, 53.5, 9.25, 6, right],

        ["SETUP", "Setup", 175.75, 15.25, 10, 6, left],
        ["USER", "User", 186, 15.25, 10, 6, right],
        ["ADD_EFFECT", "Add device", 162.75, 27.25, 10.5, 10, top],
        ["DEVICE", "Device", 175.75, 27.25, 10, 10, [0.5, 0, 0, 0]],
        ["TRACK", "Mix", 186, 27.25, 10, 10, [0, 0.5, 0, 0]],
        ["ADD_TRACK", "Add track", 162.75, 37.5, 10.5, 10, bottom],
        ["BROWSE", "Browse", 175.75, 37.5, 10, 10, [0, 0, 0, 0.5]],
        ["CLIP", "Clip", 186, 37.5, 10, 10, [0, 0, 0.5, 0]],
        ["MASTERTRACK", "Master", 162.75, 53.5, 10.5, 6],
        ["REPEAT", "Repeat", 175.75, 98.625, 10, 10.25, left],
        ["ACCENT", "Accent", 186, 98.625, 10, 10.25, right],
        ["SCALES", "Scale", 175.75, 110.25, 10, 6, [0.5, 0, 0, 0]],
        ["LAYOUT", "Layout", 186, 110.25, 10, 6, [0, 0.5, 0, 0]],
        ["NOTE", "Note", 175.75, 116.5, 10, 10, [0, 0, 0, 0.5]],
        ["SESSION", "Session", 186, 116.5, 10, 10, [0, 0, 0.5, 0]],
        ["SHIFT", "Shift", 175.75, 149.375, 10, 6, left],
        ["SELECT", "Select", 186, 149.375, 10, 6, right]
    ];

    const directionalClusters = [
        {
            x: 175.75,
            y: 53.5,
            size: 20.25,
            icon: "chevron",
            controls: {
                up: ["ARROW_UP", "Arrow up"],
                right: ["ARROW_RIGHT", "Arrow right"],
                down: ["ARROW_DOWN", "Arrow down"],
                left: ["ARROW_LEFT", "Arrow left"]
            }
        },
        {
            x: 175.75,
            y: 127.375,
            size: 20.25,
            icon: "page",
            controls: {
                up: ["OCTAVE_UP", "Octave up"],
                right: ["PAGE_RIGHT", "Page right"],
                down: ["OCTAVE_DOWN", "Octave down"],
                left: ["PAGE_LEFT", "Page left"]
            }
        }
    ];

    const buttonRows = [
        {prefix: "ROW2_", y: 15.25, label: "Upper"},
        {prefix: "ROW1_", y: 53.5, label: "Lower"}
    ];

    const printedButtonLines = {
        ADD_EFFECT: ["Add", "Device"],
        ADD_TRACK: ["Add", "Track"],
        DOUBLE: ["Double", "Loop"],
        FIXED_LENGTH: ["Fixed", "Length"],
        STOP_CLIP: ["Stop", "Clip"]
    };
    // Printed hardware legends; input addresses remain SCENE1 through SCENE8.
    const sceneDivisions = ["1/32t", "1/32", "1/16t", "1/16", "1/8t", "1/8", "1/4t", "1/4"];

    const encoders = [
        ["TEMPO", "Tempo", 5, 3.75, 8.5, 8.5],
        ["PLAY_POSITION", "Swing", 21.25, 3.75, 8.5, 8.5],
        ...Array.from({length: 8}, (_, index) => [
            `KNOB${index + 1}`,
            `${index + 1}`,
            gridColumnX(index) + (grid.cellWidth - 8.5) / 2,
            3.75,
            8.5,
            8.5
        ]),
        ["MASTER_KNOB", "Master", 181.625, 3.75, 8.5, 8.5]
    ];

    function svgElement(name, attributes = {}) {
        const element = document.createElementNS(SVG_NS, name);
        for (const [key, value] of Object.entries(attributes))
            element.setAttribute(key, String(value));
        return element;
    }

    function buttonAddress(symbolicName) {
        return `push.button.${symbolicName.toLowerCase().replaceAll("_", "-")}`;
    }

    function continuousAddress(symbolicName) {
        return `push.continuous.${symbolicName.toLowerCase().replaceAll("_", "-")}`;
    }

    function registerControl(group, address, debugName, label, inputKind, hoverTouch = true) {
        group.classList.add("control");
        group.dataset.controlId = address;
        group.dataset.debugName = debugName;
        group.dataset.label = label;
        group.dataset.inputKind = inputKind;
        group.dataset.lit = "false";
        group.setAttribute("role", "button");
        group.setAttribute("tabindex", "0");
        group.setAttribute("aria-label", `${label} (${address})`);

        if (inputKind === "BUTTON" || inputKind === "PAD") {
            group.addEventListener("pointerdown", event => {
                event.preventDefault();
                if (inputKind === "PAD")
                    selectPressurePad(address);
                group.setPointerCapture(event.pointerId);
                activePointers.set(event.pointerId, {address, inputKind});
                beginEdge(address, inputKind);
            });
            group.addEventListener("pointerup", event => releasePointer(event.pointerId));
            group.addEventListener("pointercancel", event => releasePointer(event.pointerId));
            group.addEventListener("keydown", event => {
                if ((event.key === " " || event.key === "Enter") && !event.repeat) {
                    event.preventDefault();
                    if (inputKind === "PAD")
                        selectPressurePad(address);
                    beginEdge(address, inputKind);
                }
            });
            group.addEventListener("keyup", event => {
                if (event.key === " " || event.key === "Enter") {
                    event.preventDefault();
                    endEdge(address, inputKind);
                }
            });
        }
        else if (inputKind === "TOUCH" && hoverTouch) {
            group.addEventListener("pointerenter", () => setTouched(address, true));
            group.addEventListener("pointerleave", () => {
                if (!group.classList.contains("is-turning"))
                    setTouched(address, false);
            });
        }
        controlsByAddress.set(address, group);
        controlsRoot.append(group);
    }

    function releasePointer(pointerId) {
        const active = activePointers.get(pointerId);
        if (!active)
            return;
        activePointers.delete(pointerId);
        endEdge(active.address, active.inputKind);
    }

    function beginEdge(address, inputKind) {
        if (activeInjectedEdges.has(address))
            return;
        activeInjectedEdges.set(address, inputKind);
        setPressed(address, true, "DOWN");
        queueDebugInput(address, inputKind, "BEGIN", 127);
    }

    function endEdge(address, inputKind) {
        if (!activeInjectedEdges.has(address))
            return;
        activeInjectedEdges.delete(address);
        setPressed(address, false, "UP");
        queueDebugInput(address, inputKind, "END", 0);
    }

    function setTouched(address, touched) {
        if (touched === touchedControls.has(address))
            return;
        const control = findControl(address);
        if (!control)
            return;
        control.classList.toggle("is-touched", touched);
        if (touched)
            touchedControls.add(address);
        else
            touchedControls.delete(address);
        queueDebugInput(address, "TOUCH", touched ? "BEGIN" : "END", touched ? 127 : 0);
    }

    // A negative radius cuts a straight chamfer instead of rounding the corner.
    function facePath(x, y, width, height, corners = [0.5, 0.5, 0.5, 0.5]) {
        const [tl, tr, br, bl] = corners.map(Math.abs);
        const turn = (index, cx, cy, endX, endY) =>
            corners[index] > 0 ? `Q${cx} ${cy} ${endX} ${endY}` : `L${endX} ${endY}`;
        const endX = x + width;
        const endY = y + height;
        return `M${x + tl} ${y} H${endX - tr} ${turn(1, endX, y, endX, y + tr)}
            V${endY - br} ${turn(2, endX, endY, endX - br, endY)}
            H${x + bl} ${turn(3, x, endY, x, endY - bl)}
            V${y + tl} ${turn(0, x, y, x + tl, y)} Z`;
    }

    function createButton([symbolicName, label, x, y, width, height, corners]) {
        const displayRow = symbolicName.startsWith("ROW");
        const scene = symbolicName.startsWith("SCENE");
        const group = displayRow
            ? PushHardware.createRowButton({x, y, width, height, row: symbolicName.startsWith("ROW1_") ? 1 : 2})
            : svgElement("g", {class: scene ? "button button-legend button-scene" : "button button-legend"});
        if (!displayRow)
            group.append(svgElement("path", {class: "control-face", d: facePath(x, y, width, height, corners)}));
        if (scene) {
            const division = svgElement("text", {class: "scene-division", x: x + 1.25, y: y + 2.85});
            division.textContent = label;
            group.append(division, svgElement("path", {
                class: "direction-icon direction-chevron scene-chevron",
                d: chevronPath("right", x + width - 2.6, y + height - 3.35, 1.6)
            }));
        }
        else if (symbolicName === "RECORD")
            group.append(svgElement("circle", {
                class: "transport-icon record-icon",
                cx: x + width / 2,
                cy: y + height / 2,
                r: Math.min(width, height) * 0.21
            }));
        else if (symbolicName === "PLAY")
        {
            const centerX = x + width / 2 + 0.2;
            const centerY = y + height / 2;
            const radius = Math.min(width, height) * 0.24;
            group.append(svgElement("path", {
                class: "transport-icon play-icon",
                d: `M ${centerX - radius * 0.75} ${centerY - radius} L ${centerX + radius} ${centerY} L ${centerX - radius * 0.75} ${centerY + radius} Z`
            }));
        }
        else if (!displayRow)
        {
            const text = svgElement("text", {class: "button-label", x: x + 1.15, y: y + 2.85});
            const lines = printedButtonLines[symbolicName] ?? [label];
            lines.forEach((line, index) => {
                const span = svgElement("tspan", {x: text.getAttribute("x"), dy: index === 0 ? 0 : 2.02});
                span.textContent = line;
                text.append(span);
            });
            group.append(text);
        }
        registerControl(group, buttonAddress(symbolicName), symbolicName, scene ? `Scene ${symbolicName.slice(5)} · ${label}` : label, "BUTTON");
    }

    function createDirectionalCluster({x, y, size, icon, controls}) {
        const centerX = x + size / 2;
        const centerY = y + size / 2;
        const faces = {
            up: `M ${x} ${y} L ${x + size} ${y} L ${centerX} ${centerY} Z`,
            right: `M ${x + size} ${y} L ${x + size} ${y + size} L ${centerX} ${centerY} Z`,
            down: `M ${x + size} ${y + size} L ${x} ${y + size} L ${centerX} ${centerY} Z`,
            left: `M ${x} ${y + size} L ${x} ${y} L ${centerX} ${centerY} Z`
        };
        const vectors = {
            up: [0, -1],
            right: [1, 0],
            down: [0, 1],
            left: [-1, 0]
        };
        for (const direction of ["up", "right", "down", "left"]) {
            const [symbolicName, label] = controls[direction];
            const pageNavigation = icon === "page";
            const group = svgElement("g", {class: `direction-pad button button-legend${pageNavigation ? " navigation-page" : ""}`});
            group.append(svgElement("path", {class: "control-face", d: faces[direction]}));
            const [dx, dy] = vectors[direction];
            const iconX = centerX + dx * size * (pageNavigation ? 0.16 : 0.335);
            const iconY = centerY + dy * size * (pageNavigation ? 0.18 : 0.335);
            group.append(svgElement("path", {
                class: "direction-icon direction-chevron",
                d: chevronPath(direction, iconX, iconY, size * (pageNavigation ? 0.045 : 0.14))
            }));
            if (pageNavigation) {
                const caption = svgElement("text", {
                    class: "navigation-label",
                    x: dx === 0 ? centerX : dx < 0 ? x + 1 : x + size - 1,
                    y: dy < 0 ? y + 4.3 : dy > 0 ? y + size - 3.0 : centerY + 0.55,
                    "text-anchor": dx === 0 ? "middle" : dx < 0 ? "start" : "end"
                });
                caption.textContent = dx === 0 ? "Octave" : "Page";
                group.append(caption);
            }
            registerControl(group, buttonAddress(symbolicName), symbolicName, label, "BUTTON");
        }
    }

    function chevronPath(direction, x, y, radius) {
        if (direction === "up")
            return `M ${x - radius} ${y + radius * 0.55} L ${x} ${y - radius * 0.55} L ${x + radius} ${y + radius * 0.55}`;
        if (direction === "right")
            return `M ${x - radius * 0.55} ${y - radius} L ${x + radius * 0.55} ${y} L ${x - radius * 0.55} ${y + radius}`;
        if (direction === "down")
            return `M ${x - radius} ${y - radius * 0.55} L ${x} ${y + radius * 0.55} L ${x + radius} ${y - radius * 0.55}`;
        return `M ${x + radius * 0.55} ${y - radius} L ${x - radius * 0.55} ${y} L ${x + radius * 0.55} ${y + radius}`;
    }

    function createButtonRows() {
        for (const row of buttonRows) {
            Array.from({length: grid.columns}, (_, index) => gridColumnX(index)).forEach((x, index) => createButton([
                `${row.prefix}${index + 1}`,
                `${index + 1}`,
                x,
                row.y,
                grid.cellWidth,
                PushHardware.BUTTON_HEIGHT
            ]));
        }
    }

    function createScenes() {
        Array.from({length: grid.rows}, (_, index) => gridRowY(index)).forEach((position, index) => createButton([
            `SCENE${index + 1}`,
            sceneDivisions[index],
            162.75,
            position,
            10.5,
            grid.cellHeight
        ]));
    }

    function createPads() {
        for (let row = 0; row < grid.rows; row++) {
            for (let column = 0; column < grid.columns; column++) {
                const index = row * grid.columns + column + 1;
                const x = gridColumnX(column);
                const y = gridRowY(grid.rows - row - 1);
                // The four pads facing the centre form Push's diamond-shaped locator.
                const corners = [0.65, 0.65, 0.65, 0.65];
                if (row === 3 && column === 3) corners[1] = -1.85;
                if (row === 3 && column === 4) corners[0] = -1.85;
                if (row === 4 && column === 3) corners[2] = -1.85;
                if (row === 4 && column === 4) corners[3] = -1.85;
                const d = facePath(x, y, grid.cellWidth, grid.cellHeight, corners);
                const group = svgElement("g", {class: "pad"});
                group.append(
                    svgElement("path", {class: "control-face", d}),
                    svgElement("path", {class: "pad-outline", d})
                );
                registerControl(group, `push.pad.${index}`, `PAD${index}`, `Pad ${index}`, "PAD");
            }
        }
    }

    function createEncoder([symbolicName, label, x, y, width, height]) {
        const group = svgElement("g", {class: "encoder"});
        const cx = x + width / 2;
        const cy = y + height / 2;
        group.append(svgElement("circle", {class: "control-face", cx, cy, r: width / 2}));
        const address = continuousAddress(symbolicName);
        registerControl(group, address, symbolicName, label, "TOUCH");
        registerEncoderTurn(group, address);
    }

    function registerEncoderTurn(group, address) {
        group.addEventListener("pointerdown", event => {
            if (event.button !== 0)
                return;
            event.preventDefault();
            if (activeEncoderDrag)
                finishEncoderDrag(activeEncoderDrag.pointerId);
            group.setPointerCapture(event.pointerId);
            group.classList.add("is-turning");
            activeEncoderDrag = {pointerId: event.pointerId, group, address, lastY: event.clientY, remainder: 0};
        });
        group.addEventListener("pointermove", event => {
            const drag = activeEncoderDrag;
            if (!drag || drag.pointerId !== event.pointerId)
                return;
            if ((event.buttons & 1) === 0) {
                finishEncoderDrag(event.pointerId);
                return;
            }
            const distance = drag.remainder + drag.lastY - event.clientY;
            const delta = Math.trunc(distance / 3);
            drag.lastY = event.clientY;
            drag.remainder = distance - delta * 3;
            if (delta !== 0)
                scheduleEncoderTurn(drag.address, delta);
        });
        const endDrag = event => finishEncoderDrag(event.pointerId);
        group.addEventListener("pointerup", endDrag);
        group.addEventListener("pointercancel", endDrag);
        group.addEventListener("lostpointercapture", endDrag);
    }

    function finishEncoderDrag(pointerId) {
        const drag = activeEncoderDrag;
        if (!drag || drag.pointerId !== pointerId)
            return;
        activeEncoderDrag = null;
        drag.group.classList.remove("is-turning");
        if (!drag.group.matches(":hover"))
            setTouched(drag.address, false);
    }

    function scheduleEncoderTurn(address, delta) {
        if (!Number.isInteger(delta) || delta === 0)
            return;
        pendingRelative.set(address, (pendingRelative.get(address) ?? 0) + delta);
        if (relativeFrame !== null)
            return;
        relativeFrame = window.requestAnimationFrame(() => {
            relativeFrame = null;
            for (const [address, total] of pendingRelative) {
                let remaining = total;
                while (remaining !== 0) {
                    const chunk = Math.max(-63, Math.min(63, remaining));
                    queueDebugInput(address, "RELATIVE", "CHANGE", chunk);
                    remaining -= chunk;
                }
            }
            pendingRelative.clear();
        });
    }

    function createTouchStrip() {
        const group = svgElement("g", {class: "touchstrip"});
        const x = 19.25;
        const y = grid.y;
        const width = 12;
        const height = grid.rows * grid.cellHeight + (grid.rows - 1) * grid.rowGap;
        const pitch = height / stripSteps;
        const position = svgElement("g", {class: "touch-position"});
        for (let dot = -1.5; dot <= 1.5; dot++)
            position.append(svgElement("circle", {cx: x + 1.6, cy: dot * pitch, r: 0.62}));
        group.append(
            svgElement("rect", {class: "touch-track", x, y, width, height, rx: 0.5}),
            svgElement("path", {
                class: "touch-rail", d: `M${x + 1.6} ${y + pitch / 2} v${height - pitch / 2}`,
                "stroke-dasharray": `0.02 ${pitch - 0.02}`
            }),
            position
        );
        const address = continuousAddress("TOUCHSTRIP");
        registerControl(group, address, "TOUCHSTRIP", "Touch strip", "TOUCH", false);
        group.dataset.stripY = String(y);
        group.dataset.stripHeight = String(height);
        const sample = event => {
            const bounds = group.querySelector(".touch-track").getBoundingClientRect();
            pendingTouchStripValue = Math.round(16383 * Math.max(0, Math.min(1, (bounds.bottom - event.clientY) / bounds.height)));
            if (touchStripTimer === null)
                touchStripTimer = window.setTimeout(flushTouchStripMotion, 40);
        };
        group.addEventListener("pointerdown", event => {
            if (event.button !== 0 || activeTouchStripPointer !== null)
                return;
            event.preventDefault();
            activeTouchStripPointer = event.pointerId;
            group.setPointerCapture(event.pointerId);
            setTouched(address, true);
            sample(event);
        });
        group.addEventListener("pointermove", event => {
            if (event.pointerId === activeTouchStripPointer)
                sample(event);
        });
        const release = event => {
            if (event.pointerId === activeTouchStripPointer)
                releaseTouchStrip();
        };
        group.addEventListener("pointerup", release);
        group.addEventListener("pointercancel", release);
        group.addEventListener("lostpointercapture", release);
        setTouchStripOutput(null);
    }

    function flushTouchStripMotion() {
        if (touchStripTimer !== null)
            window.clearTimeout(touchStripTimer);
        touchStripTimer = null;
        if (pendingTouchStripValue !== null)
            queueDebugInput("TOUCHSTRIP", "ABSOLUTE", "CHANGE", pendingTouchStripValue);
        pendingTouchStripValue = null;
    }

    function releaseTouchStrip() {
        if (activeTouchStripPointer === null)
            return;
        flushTouchStripMotion();
        activeTouchStripPointer = null;
        setTouched(continuousAddress("TOUCHSTRIP"), false);
    }

    function setTouchStripOutput(output) {
        const group = findControl("TOUCHSTRIP");
        const enabled = output && output.mode !== "OFF" && Number.isInteger(output.value) && output.value >= 0 && output.value <= 16383;
        group.querySelector(".touch-position").style.display = enabled ? "" : "none";
        if (enabled) {
            const height = Number(group.dataset.stripHeight);
            // Leave room for both ends of the four-dot marker.
            const inset = height * 2 / stripSteps;
            const y = Number(group.dataset.stripY) + inset + (height - inset * 2) * (1 - output.value / 16383);
            group.querySelector(".touch-position").setAttribute("transform", `translate(0 ${y})`);
        }
        group.dataset.stripMode = enabled ? output.mode : "OFF";
        group.dataset.stripValue = enabled ? String(output.value) : "";
    }

    function resolveAddress(reference) {
        if (typeof reference !== "string")
            return "";
        if (reference.startsWith("push."))
            return reference.toLowerCase();
        if (/^PAD([1-9]|[1-5][0-9]|6[0-4])$/.test(reference))
            return `push.pad.${reference.slice(3)}`;
        if (/^(KNOB[1-8]|TEMPO|PLAY_POSITION|MASTER_KNOB|TOUCHSTRIP)$/.test(reference))
            return continuousAddress(reference);
        return buttonAddress(reference);
    }

    function findControl(reference) {
        return controlsByAddress.get(resolveAddress(reference));
    }

    function inspect(control) {
        if (!control || control === inspectedControl)
            return;
        inspectedControl = control;
        const {label, debugName, controlId} = control.dataset;
        const row = buttonRows.find(item => debugName.startsWith(item.prefix));
        if (row)
            controlName.textContent = `${row.label} ${label}`;
        else
            controlName.textContent = debugName.startsWith("KNOB") ? `Encoder ${label}` : label;
        controlAddress.textContent = controlId;
        inspectLight();
    }

    function inspectLight() {
        const color = inspectedControl.style.getPropertyValue("--light");
        if (color !== controlLight.textContent) {
            controlLight.textContent = color;
            controlLight.style.setProperty("--swatch", color);
        }
    }

    function queueDebugInput(reference, kind, phase, value) {
        const control = findControl(reference);
        const address = control?.dataset.controlId ?? resolveAddress(reference);
        const run = async () => {
            if (!liveState.inputSession) {
                if (location.protocol !== "file:" && !demoActive())
                    status.textContent = "Waiting for Bitwig debug input";
                return false;
            }
            try {
                const response = await fetch("/api/input", {
                    method: "POST",
                    headers: {"Content-Type": "application/json"},
                    body: JSON.stringify({
                        session: liveState.inputSession,
                        control: address,
                        kind,
                        phase,
                        value
                    })
                });
                const result = await response.json().catch(() => ({}));
                if (!response.ok) {
                    status.textContent = `Input rejected · ${result.error ?? response.status}`;
                    liveState.lastInputAt = performance.now();
                    return false;
                }
                return true;
            }
            catch (_error) {
                status.textContent = "Waiting for local debug input bridge";
                liveState.lastInputAt = performance.now();
                return false;
            }
        };
        const request = inputRequestChain.then(run);
        inputRequestChain = request.then(() => undefined, () => undefined);
        return request;
    }

    function selectPressurePad(reference) {
        const address = resolveAddress(reference);
        const match = /^push\.pad\.([1-9]|[1-5][0-9]|6[0-4])$/.exec(address);
        if (!match)
            return false;
        const nextPad = Number(match[1]);
        if (nextPad !== selectedPressurePad) {
            if (pendingPressure !== 0)
                queueDebugInput(`PAD${selectedPressurePad}`, "POLY_PRESSURE", "CHANGE", 0);
            selectedPressurePad = nextPad;
            pendingPressure = 0;
            pressureSlider.value = "0";
            updatePressureReadout();
        }
        pressureTarget.textContent = `Pad ${selectedPressurePad}`;
        controlsRoot.querySelectorAll(".pad").forEach(pad => pad.classList.toggle(
            "is-pressure-target",
            pad.dataset.controlId === `push.pad.${selectedPressurePad}`));
        return true;
    }

    function updatePressureReadout() {
        pressureValue.value = String(pendingPressure);
        pressureSlider.style.setProperty("--level", `${100 * pendingPressure / 127}%`);
    }

    function schedulePressure(value, immediate = false) {
        pendingPressure = Math.max(0, Math.min(127, Number(value)));
        updatePressureReadout();
        if (pressureTimer !== null) {
            if (!immediate)
                return;
            window.clearTimeout(pressureTimer);
            pressureTimer = null;
        }
        const send = () => {
            pressureTimer = null;
            queueDebugInput(`PAD${selectedPressurePad}`, "POLY_PRESSURE", "CHANGE", pendingPressure);
        };
        if (immediate)
            send();
        else
            pressureTimer = window.setTimeout(send, 40);
    }

    function releaseBrowserInputs() {
        releaseTouchStrip();
        for (const [address, kind] of [...activeInjectedEdges])
            endEdge(address, kind);
        for (const address of [...touchedControls])
            setTouched(address, false);
        if (activeEncoderDrag)
            finishEncoderDrag(activeEncoderDrag.pointerId);
    }

    function setPressed(reference, pressed, phase = pressed ? "DOWN" : "UP", announce = true) {
        const control = findControl(reference);
        if (!control)
            return false;
        control.classList.toggle("is-pressed", pressed);
        control.setAttribute("aria-pressed", String(pressed));
        if (announce) {
            window.dispatchEvent(new CustomEvent("push-surface-input", {
                detail: {
                    controlId: control.dataset.controlId,
                    debugName: control.dataset.debugName,
                    phase,
                    pressed
                }
            }));
        }
        return true;
    }

    function setLight(reference, color, blinkColor = null, fast = false) {
        const control = findControl(reference);
        if (!control)
            return false;
        // Palette zero is an unlit surface. Keep its transmitted RGB in the inspector.
        control.dataset.lit = String(Boolean(color && color !== "#000000"));
        const rate = fast ? "fast" : "slow";
        control.dataset.blink = blinkColor ? rate : "none";
        control.style.setProperty("--light", color ?? "");
        control.style.setProperty("--blink-light", blinkColor ?? "");
        if (control === inspectedControl)
            inspectLight();
        return true;
    }

    function clearDisplay() {
        liveState.displayGeneration += 1;
        // Reset/demo replaces the visible image, so the next live sample must restore it even
        // when the host picture has not changed.
        liveState.displayRevision = -1;
        liveState.pendingDisplay = null;
        displayImage.removeAttribute("href");
        displayImage.removeAttributeNS(XLINK_NS, "href");
        if (liveState.displayObjectUrl) {
            URL.revokeObjectURL(liveState.displayObjectUrl);
            liveState.displayObjectUrl = "";
        }
    }

    function queueLiveDisplay(source, revision, contentRevision) {
        liveState.pendingDisplay = {source, revision, contentRevision, generation: liveState.displayGeneration};
        if (!liveState.displayLoadActive)
            void loadNewestDisplay();
    }

    async function loadNewestDisplay() {
        const requested = liveState.pendingDisplay;
        if (!requested)
            return;
        liveState.pendingDisplay = null;
        liveState.displayLoadActive = true;
        let objectUrl = "";
        try {
            if (requested.generation !== liveState.displayGeneration)
                return;
            const response = await fetch(requested.source, {cache: "no-store"});
            if (!response.ok)
                throw new Error(`display returned ${response.status}`);
            objectUrl = URL.createObjectURL(await response.blob());
            if (requested.generation !== liveState.displayGeneration)
                return;
            await new Promise((resolve, reject) => {
                const loaded = () => {
                    displayImage.removeEventListener("error", failed);
                    resolve();
                };
                const failed = () => {
                    displayImage.removeEventListener("load", loaded);
                    reject(new Error("display image could not be decoded"));
                };
                displayImage.addEventListener("load", loaded, {once: true});
                displayImage.addEventListener("error", failed, {once: true});
                displayImage.setAttribute("href", objectUrl);
            });
            if (requested.generation !== liveState.displayGeneration)
                return;
            const previous = liveState.displayObjectUrl;
            liveState.displayObjectUrl = objectUrl;
            objectUrl = "";
            displayImage.dataset.revision = String(requested.revision);
            if (previous)
                URL.revokeObjectURL(previous);
        }
        catch (_error) {
            // Content can remain unchanged indefinitely. Permit the next observation to retry
            // a failed fetch/decode without invalidating a newer pending image generation.
            if (requested.generation === liveState.displayGeneration && liveState.displayRevision === requested.contentRevision)
                liveState.displayRevision = -1;
        }
        finally {
            if (objectUrl)
                URL.revokeObjectURL(objectUrl);
            liveState.displayLoadActive = false;
            if (liveState.pendingDisplay)
                void loadNewestDisplay();
        }
    }

    function demoActive() {
        return document.body.dataset.mode === "demo";
    }

    function reset() {
        document.body.dataset.mode = "preview";
        for (const address of controlsByAddress.keys()) {
            setPressed(address, false, "UP", false);
            setLight(address, null);
        }
        clearDisplay();
        setTouchStripOutput(null);
        status.title = "";
        status.textContent = "Preview";
    }

    // A static mixer and matching clip columns for inspecting the surface without Bitwig.
    // Clip masks run from the top scene to the bottom, opposite to pad numbering.
    const demoTracks = [
        {name: "Drums", color: "#43d2b9", clips: "11111011", db: -2.4, level: 60},
        {name: "Perc",  color: "#44c8ff", clips: "01110110", db: -6.0, level: 44},
        {name: "Bass",  color: "#5a82ff", clips: "11011100", db: -3.5, level: 52},
        {name: "Keys",  color: "#bc76f0", clips: "10111010", db: -8.0, level: 32},
        {name: "Lead",  color: "#fe55b8", clips: "00110110", db: -5.2, level: 47},
        {name: "Vocal", color: "#ff636f", clips: "01111000", db: -4.0, level: 38},
        {name: "FX",    color: "#ff833e", clips: "10101100", db: -9.5, level: 22},
        {name: "Loops", color: "#fac874", clips: "11011001", db: -6.5, level: 31}
    ];

    function drawDemoMixer() {
        const tabs = ["Volume", "Pan", "Send A", "Send B", "Send C", "Send D", "Return", "Master"];
        demoTracks.forEach(({name, color, db, level}, index) => {
            const channel = svgElement("g", {transform: `translate(${index * 120} 0)`});
            const selected = index === 0;
            const label = (x, y, text, size, fill) => {
                const node = svgElement("text", {x, y, fill, "font-size": size});
                node.textContent = text;
                channel.append(node);
            };
            if (selected)
                channel.append(svgElement("rect", {width: 118, height: 19, fill: "#eee"}));
            label(8, 15, tabs[index], 16, selected ? "black" : "#ddd");
            label(8, 48, db.toFixed(1), 26, "white");
            label(67, 48, "dB", 14, "#bbb");
            for (const x of [10, 31]) {
                const height = x === 10 ? level : level - 5;
                channel.append(svgElement("rect", {x, y: 57, width: 18, height: 80, fill: "#333"}),
                    svgElement("rect", {x, y: 137 - height, width: 18, height, fill: color}));
            }
            const marker = 75 - db * 3;
            channel.append(svgElement("path", {d: `M60 ${marker} h18 V137`, stroke: color, "stroke-width": 3, fill: "none"}));
            channel.append(svgElement("rect", {y: 141, width: selected ? 118 : 3, height: 19, fill: color}));
            label(9, 156, name, 16, selected ? "black" : color);
            demoDisplay.append(channel);
        });
    }

    function showDemo() {
        reset();
        document.body.dataset.mode = "demo";
        if (!demoDisplay.childElementCount)
            drawDemoMixer();
        demoTracks.forEach(({color, clips}, column) => {
            setLight(`ROW1_${column + 1}`, color);
            for (let row = 0; row < grid.rows; row++) {
                if (clips[row] === "1")
                    setLight(`PAD${(grid.rows - row - 1) * grid.columns + column + 1}`, color);
            }
        });
        for (const button of ["ROW2_1", "TRACK", "SESSION", "SCENE4", "ARROW_RIGHT", "ARROW_DOWN", "PAGE_RIGHT", "OCTAVE_UP"])
            setLight(button, "#ffffff");
        setLight("PLAY", "#54ecb7");
        setLight("RECORD", "#ff5064");
        setLight("AUTOMATION", "#ff5064");
        setTouchStripOutput({mode: "PITCH_BEND", value: 8192});
    }

    function cssColor(rgb) {
        return typeof rgb === "string" && /^[0-9A-Fa-f]{6}$/.test(rgb) ? `#${rgb}` : null;
    }

    function applyDebugState(state) {
        if (!state || typeof state !== "object")
            return;

        const input = state.input && typeof state.input === "object" ? state.input : {};
        liveState.inputSession = input.connected && typeof input.session === "string" ? input.session : "";
        const displayRevision = Number(state.display?.revision ?? -1);
        // An empty bridge poll must not wipe the offline preview. Real output always wins.
        if (demoActive()) {
            if (!state.connected && !liveState.inputSession && displayRevision < 0)
                return;
            reset();
        }
        const mode = state.connected || displayRevision >= 0 ? "live" : "waiting";
        if (document.body.dataset.mode !== mode) {
            document.body.dataset.mode = mode;
            liveState.lastInputAt = -Infinity;
        }
        const inputStatus = input.status && typeof input.status === "object" ? input.status : null;
        if (inputStatus?.requestId && inputStatus.requestId !== liveState.inputStatusRequest) {
            liveState.inputStatusRequest = inputStatus.requestId;
            if (inputStatus.state === "FAILED" || inputStatus.state === "RELEASED") {
                status.textContent = `Input ${inputStatus.state.toLowerCase()} · ${inputStatus.message || inputStatus.control}`;
                liveState.lastInputAt = performance.now();
            }
        }

        const lights = state.lights && typeof state.lights === "object" ? state.lights : {};
        setTouchStripOutput(state.touchStrip);
        for (const address of controlsByAddress.keys()) {
            const light = lights[address];
            setLight(address, cssColor(light?.rgb), cssColor(light?.blinkRgb), light?.fast);
        }

        const pressed = new Set(Array.isArray(state.pressed) ? state.pressed : []);
        for (const controlId of new Set([...liveState.pressed, ...pressed])) {
            const wasPressed = liveState.pressed.has(controlId);
            const isPressed = pressed.has(controlId);
            setPressed(controlId, isPressed, isPressed ? "DOWN" : "UP", false);
            if (wasPressed !== isPressed) {
                const control = findControl(controlId);
                if (control) {
                    status.textContent = `Live · ${control.dataset.debugName} · ${isPressed ? "DOWN" : "UP"}`;
                    liveState.lastInputAt = performance.now();
                }
            }
        }
        liveState.pressed = pressed;

        const events = Array.isArray(state.events) ? state.events : [];
        const newestEventSequence = events.reduce((newest, event) => Math.max(newest, Number(event.sequence ?? -1)), -1);
        if (liveState.eventSequence < 0)
            liveState.eventSequence = newestEventSequence;
        else
        {
            for (const event of events) {
                const sequence = Number(event.sequence ?? -1);
                if (sequence <= liveState.eventSequence)
                    continue;
                const control = findControl(event.control);
                if (control) {
                    control.classList.remove("debug-pulse");
                    void control.getBoundingClientRect();
                    control.classList.add("debug-pulse");
                    window.setTimeout(() => control.classList.remove("debug-pulse"), 480);
                    const value = Number.isFinite(Number(event.value)) ? ` · ${event.value}` : "";
                    status.textContent = `Debug · ${control.dataset.debugName} · ${event.kind ?? "INPUT"} ${event.phase}${value}`;
                    liveState.lastInputAt = performance.now();
                }
                liveState.eventSequence = sequence;
            }
        }

        const contentRevision = String(state.display?.contentRevision ?? displayRevision);
        if (displayRevision >= 0 && contentRevision !== liveState.displayRevision) {
            queueLiveDisplay(`${state.display.url}?revision=${encodeURIComponent(contentRevision)}`, displayRevision, contentRevision);
            liveState.displayRevision = contentRevision;
        }

        status.title = state.connected ? `Output ${state.revision} · ${Object.keys(lights).length} lights` : "";
        if (performance.now() - liveState.lastInputAt <= 1200)
            return;
        if (state.connected)
            status.textContent = liveState.inputSession ? "Live · input ready" : "Live · input off";
        else
            status.textContent = displayRevision >= 0 ? "Display only" : "Waiting for Bitwig";
    }

    async function pollDebugState() {
        try {
            const response = await fetch("/api/state", {cache: "no-store"});
            if (!response.ok)
                throw new Error(`debug state returned ${response.status}`);
            applyDebugState(await response.json());
        }
        catch (_error) {
            if (!demoActive()) {
                document.body.dataset.mode = "waiting";
                status.title = "";
                status.textContent = "Waiting for local debug bridge";
            }
        }
    }

    function requestDebugState() {
        liveState.stateFetchPending = true;
        if (liveState.stateFetchActive)
            return;
        liveState.stateFetchActive = true;
        void (async () => {
            do {
                liveState.stateFetchPending = false;
                await pollDebugState();
            }
            while (liveState.stateFetchPending);
            liveState.stateFetchActive = false;
        })();
    }

    function startLiveUpdates() {
        if (location.protocol === "http:" || location.protocol === "https:") {
            requestDebugState();
            if ("EventSource" in window) {
                const events = new EventSource("/api/events");
                events.addEventListener("state", requestDebugState);
                window.addEventListener("beforeunload", () => events.close(), {once: true});
                window.setInterval(requestDebugState, 1000);
            }
            else
                window.setInterval(requestDebugState, 100);
            return;
        }
        showDemo();
    }

    buttons.forEach(createButton);
    directionalClusters.forEach(createDirectionalCluster);
    createButtonRows();
    createScenes();
    createPads();
    encoders.forEach(createEncoder);
    createTouchStrip();
    reset();
    selectPressurePad("PAD1");

    // Restore the focused control when the pointer leaves, and vice versa.
    controlsRoot.addEventListener("pointerover", event => inspect(event.target.closest(".control")));
    controlsRoot.addEventListener("focusin", event => inspect(event.target.closest(".control")));
    controlsRoot.addEventListener("pointerout", () => inspect(controlsRoot.querySelector(".control:focus")));
    controlsRoot.addEventListener("focusout", () => inspect(controlsRoot.querySelector(".control:hover")));

    document.querySelector("#demo-button").addEventListener("click", showDemo);
    document.querySelector("#reset-button").addEventListener("click", reset);
    pressureSlider.addEventListener("input", event => schedulePressure(event.target.value));
    pressureSlider.addEventListener("change", event => schedulePressure(event.target.value, true));
    window.addEventListener("blur", releaseBrowserInputs);
    window.setInterval(() => {
        for (const [address, kind] of activeInjectedEdges)
            queueDebugInput(address, kind, "KEEPALIVE", 0);
        for (const address of touchedControls)
            queueDebugInput(address, "TOUCH", "KEEPALIVE", 0);
    }, 1000);

    startLiveUpdates();
})();

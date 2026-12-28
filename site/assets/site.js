(function () {
  "use strict";
  var calm = window.matchMedia("(prefers-reduced-motion: reduce)");
  var root = document.documentElement;

  /* Zoom. The same travel as in the app: even steps of enlargement, a soft start and end,
     and a new choice on the way keeps the speed it already has. */
  var barrel = document.getElementById("barrel");
  if (barrel) {
    var MOST = Math.log(5), RADIUS = 620, SPREAD = 0.52;
    var fit = function () { RADIUS = Math.max(225, Math.min(620, barrel.clientWidth * 0.59)); };
    fit(); window.addEventListener("resize", function () { fit(); draw(); });
    var ticks = document.getElementById("ticks"), stops = [].slice.call(barrel.querySelectorAll("button"));
    var marks = [], at = 0, speed = 0, move = null, frame = 0, detail = null;
    var line = function (value, length) {
      var l = document.createElementNS("http://www.w3.org/2000/svg", "line");
      l.setAttribute("y1", 0); l.setAttribute("y2", length); ticks.appendChild(l); marks.push([l, value]);
    };
    /* The scale runs on beyond both ends, as on a real ring. */
    for (var v = -34; v <= 58; v++) line(v * 0.1 * Math.LN2, 18);
    [1, 2, 5].forEach(function (n) { line(Math.log(n), 32); });

    var place = function (el, value, isButton) {
      var angle = (value - at) * SPREAD, x = Math.sin(angle) * RADIUS, seen = Math.abs(angle) < 1.5;
      if (isButton) {
        el.style.transform = "translateX(" + x + "px) scaleX(" + Math.max(0.05, Math.cos(angle)) + ")";
        el.style.visibility = seen ? "" : "hidden";
      } else {
        el.setAttribute("x1", x); el.setAttribute("x2", x);
        el.setAttribute("opacity", seen ? Math.max(0, Math.cos(angle)) : 0);
      }
    };
    var draw = function () {
      root.style.setProperty("--z", Math.exp(at).toFixed(4));
      marks.forEach(function (m) { place(m[0], m[1], false); });
      stops.forEach(function (b) { place(b, Math.log(+b.dataset.zoom), true); });
      if (detail) detail.forEach(function (d) { d.classList.toggle("on", at > 1.1); });
    };
    var screens = [].slice.call(document.querySelectorAll(".row .ui"));
    var base = screens.length ? screens[0].getAttribute("src").replace(/ui-a-1\.webp$/, "") : "";
    var chosen = 1;
    var choose = function (zoom) {
      if (zoom === chosen) return;
      chosen = zoom;
      stops.forEach(function (b) { b.setAttribute("aria-pressed", String(+b.dataset.zoom === zoom)); });
      screens.forEach(function (s, i) { s.src = base + "ui-" + "adcbe"[i] + "-" + zoom + ".webp"; });
    };
    var nearest = function (value) {
      return [1, 2, 5].reduce(function (a, b) { return Math.abs(Math.log(b) - value) < Math.abs(Math.log(a) - value) ? b : a; });
    };
    var prepare = function () { /* Pictures that only the zoom needs. */
      if (detail) return;
      [2, 5].forEach(function (z) { "adcbe".split("").forEach(function (k) { new Image().src = base + "ui-" + k + "-" + z + ".webp"; }); });
      detail = [].map.call(document.querySelectorAll(".row .view"), function (view) {
        var box = document.createElement("div"), i = new Image(); box.className = "scene near"; i.alt = ""; i.src = base + "cena-perto.webp"; box.appendChild(i); view.appendChild(box); return box;
      });
    };
    var step = function (now) {
      frame = 0;
      if (!move) return;
      var t = Math.min(1, (now - move.start) / move.time), s = move.time / 1000, a = move.from, b = move.to, m = move.speed * s;
      var h = 2 * t * t * t - 3 * t * t + 1, k = t * t * t - 2 * t * t + t;
      at = h * a + k * m + (1 - h) * b;
      speed = ((6 * t * t - 6 * t) * (a - b) + (3 * t * t - 4 * t + 1) * m) / s;
      if (t === 1) { move = null; speed = 0; at = b; }
      draw();
      if (move) frame = requestAnimationFrame(step);
    };
    var glide = function (zoom) {
      prepare(); choose(zoom);
      var to = Math.log(zoom);
      if (calm.matches) { at = to; speed = 0; move = null; draw(); return; }
      var far = Math.abs(to - at) / Math.LN2, time = Math.min(1000, 300 + 140 * far) * 1.25;
      var most = 3 * Math.abs(to - at) / (time / 1000), from = to > at ? Math.max(0, Math.min(speed, most)) : Math.min(0, Math.max(speed, -most));
      move = { from: at, to: to, start: performance.now(), time: time, speed: from };
      if (!frame) frame = requestAnimationFrame(step);
    };
    stops.forEach(function (b) { b.addEventListener("click", function () { if (!dragged) glide(+b.dataset.zoom); }); });
    var held = null, dragged = false;
    barrel.addEventListener("pointerdown", function (e) { if (e.button) return; prepare(); held = { x: e.clientX, at: at }; dragged = false; });
    window.addEventListener("pointermove", function (e) {
      if (!held) return;
      if (!dragged && Math.abs(e.clientX - held.x) < 6) return;
      dragged = true; move = null; speed = 0;
      at = Math.max(0, Math.min(MOST, held.at - (e.clientX - held.x) / RADIUS / SPREAD));
      choose(nearest(at)); draw(); e.preventDefault();
    });
    ["pointerup", "pointercancel"].forEach(function (n) { window.addEventListener(n, function () { held = null; setTimeout(function () { dragged = false; }, 0); }); });
    draw();

    /* On a narrow screen the phones slide in front of the scene, like windows. */
    var shelf = document.getElementById("shelf"), row = shelf.querySelector(".row"), waiting = false;
    shelf.addEventListener("scroll", function () {
      if (waiting) return; waiting = true;
      requestAnimationFrame(function () {
        waiting = false;
        var most = shelf.scrollWidth - shelf.clientWidth;
        row.style.setProperty("--slide", most > 0 ? (shelf.scrollLeft / most).toFixed(4) : 0);
      });
    }, { passive: true });

    /* The opening: the picture arrives from 2× and settles at 1×, once. */
    if (!calm.matches && window.scrollY < 200) { at = Math.log(1.6); draw(); window.addEventListener("load", function () { move = { from: at, to: 0, start: performance.now() + 60, time: 1100, speed: 0 }; frame = requestAnimationFrame(step); }); }
  }

  var compare = document.getElementById("compare");
  if (compare) compare.querySelector("input").addEventListener("input", function () { compare.style.setProperty("--at", this.value + "%"); });

  var modes = document.getElementById("modes");
  if (modes) modes.addEventListener("click", function (e) {
    var button = e.target.closest("button"); if (!button) return;
    modes.querySelectorAll("li").forEach(function (li) {
      var on = li.contains(button); li.classList.toggle("on", on); li.querySelector("button").setAttribute("aria-pressed", String(on));
    });
  });

  document.querySelectorAll(".copy").forEach(function (b) {
    b.addEventListener("click", function () {
      var name = b.dataset.name = b.dataset.name || b.textContent;
      navigator.clipboard.writeText(b.dataset.copy).then(function () { b.textContent = root.lang === "en" ? "Copied" : "Copiado"; setTimeout(function () { b.textContent = name; }, 2000); });
    });
  });
})();

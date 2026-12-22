/* ==========================================================================
   Chintan Vadgama — shared site script
   Nav, mobile menu, scroll spy, reveal-on-scroll, clock, lightbox, helpers.
   Exposes window.CV for the page scripts.
   ========================================================================== */
(function () {
  "use strict";

  var doc = document;
  var root = doc.documentElement;
  root.classList.add("js");

  var reduceMotion = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  /* ---------- Helpers ---------- */
  function esc(value) {
    return String(value == null ? "" : value)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function pad(n) {
    return n < 10 ? "0" + n : String(n);
  }

  // Ask Google Play's image CDN for a sharper copy; leave every other URL alone.
  function hiRes(url, width) {
    if (!url) return url;
    if (/^https?:\/\/play-lh\.googleusercontent\.com\//i.test(url)) {
      return url.replace(/=[\w-]*$/, "") + "=w" + (width || 1600) + "-rw";
    }
    return url;
  }

  function isExternal(href) {
    return /^https?:\/\//i.test(href || "");
  }

  function fetchJSON(url) {
    return fetch(url, { cache: "no-cache" }).then(function (res) {
      if (!res.ok) throw new Error(url + " responded " + res.status);
      return res.json();
    });
  }

  var ICONS = {
    arrow: '<svg class="arr" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="square" aria-hidden="true"><path d="M4 12h15M13 6l6 6-6 6"/></svg>',
    arrowLeft: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="square" aria-hidden="true"><path d="M20 12H5M11 6l-6 6 6 6"/></svg>',
    ext: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="square" aria-hidden="true"><path d="M7 17L17 7M8 7h9v9"/></svg>',
    play: '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M7 4.5v15l13-7.5z"/></svg>',
    close: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true"><path d="M5 5l14 14M19 5L5 19"/></svg>',
    plus: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>',
    minus: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true"><path d="M5 12h14"/></svg>',
    prev: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="square" aria-hidden="true"><path d="M15 5l-7 7 7 7"/></svg>',
    next: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="square" aria-hidden="true"><path d="M9 5l7 7-7 7"/></svg>'
  };

  /* ---------- Broken images get a tidy placeholder ---------- */
  doc.addEventListener("error", function (e) {
    var t = e.target;
    if (t && t.tagName === "IMG") {
      var box = t.closest(".media");
      if (box) box.classList.add("is-broken");
    }
  }, true);

  /* ---------- Reveal on scroll ---------- */
  var revealIO = "IntersectionObserver" in window
    ? new IntersectionObserver(function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            entry.target.classList.add("in");
            revealIO.unobserve(entry.target);
          }
        });
      }, { rootMargin: "0px 0px -6% 0px", threshold: 0.06 })
    : null;

  function reveal(scope) {
    (scope || doc).querySelectorAll(".rv:not(.in)").forEach(function (el) {
      if (revealIO) revealIO.observe(el);
      else el.classList.add("in");
    });
  }

  /* ---------- Nav: solid background after scrolling ---------- */
  var nav = doc.querySelector(".nav");
  function onScroll() {
    if (nav) nav.classList.toggle("is-scrolled", window.scrollY > 24);
  }
  window.addEventListener("scroll", onScroll, { passive: true });

  /* ---------- Mobile menu (cloned from the desktop links) ---------- */
  function buildMenu() {
    var links = doc.querySelector(".nav-links");
    var toggle = doc.querySelector(".nav-toggle");
    if (!links || !toggle) return;

    var menu = doc.createElement("div");
    menu.className = "menu";
    menu.id = "site-menu";
    menu.setAttribute("aria-label", "Menu");
    menu.setAttribute("inert", "");

    var list = doc.createElement("nav");
    list.className = "menu-links";
    list.setAttribute("aria-label", "Mobile");
    links.querySelectorAll("a").forEach(function (a) {
      list.appendChild(a.cloneNode(true));
    });
    menu.appendChild(list);

    var socials = doc.querySelector(".foot [data-socials]");
    var foot = doc.createElement("div");
    foot.className = "menu-foot";
    foot.innerHTML =
      '<a class="btn btn-gold" href="mailto:chintan.vadgama09@gmail.com">Let\u2019s connect ' + ICONS.arrow + "</a>" +
      '<span class="mail">chintan.vadgama09@gmail.com</span>';
    if (socials) {
      var copy = socials.cloneNode(true);
      copy.hidden = false;
      foot.appendChild(copy);
    }
    menu.appendChild(foot);
    nav.insertAdjacentElement("afterend", menu);

    toggle.setAttribute("aria-controls", "site-menu");
    toggle.setAttribute("aria-expanded", "false");

    function setOpen(open) {
      root.classList.toggle("menu-open", open);
      toggle.setAttribute("aria-expanded", String(open));
      toggle.setAttribute("aria-label", open ? "Close menu" : "Open menu");
      if (open) menu.removeAttribute("inert");
      else menu.setAttribute("inert", "");
    }

    toggle.addEventListener("click", function () {
      setOpen(!root.classList.contains("menu-open"));
    });
    menu.addEventListener("click", function (e) {
      if (e.target.closest("a")) setOpen(false);
    });
    doc.addEventListener("keydown", function (e) {
      if (e.key === "Escape" && root.classList.contains("menu-open")) {
        setOpen(false);
        toggle.focus();
      }
    });
    window.addEventListener("resize", function () {
      if (window.innerWidth > 960 && root.classList.contains("menu-open")) setOpen(false);
    });
  }

  /* ---------- Scroll spy for in-page links ---------- */
  function scrollSpy() {
    var links = doc.querySelectorAll("[data-spy]");
    if (!links.length || !("IntersectionObserver" in window)) return;
    var map = {};
    links.forEach(function (a) {
      var id = a.getAttribute("data-spy");
      (map[id] = map[id] || []).push(a);
    });
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (!entry.isIntersecting) return;
        links.forEach(function (a) { a.classList.remove("is-active"); });
        (map[entry.target.id] || []).forEach(function (a) { a.classList.add("is-active"); });
      });
    }, { rootMargin: "-45% 0px -50% 0px" });
    doc.querySelectorAll("section[id]").forEach(function (s) { io.observe(s); });
  }

  /* ---------- Small bits ---------- */
  function fillYear() {
    doc.querySelectorAll("[data-year]").forEach(function (el) {
      el.textContent = String(new Date().getFullYear());
    });
  }

  function startClock() {
    var els = doc.querySelectorAll("[data-clock]");
    if (!els.length) return;
    var fmt;
    try {
      fmt = new Intl.DateTimeFormat("en-GB", { hour: "2-digit", minute: "2-digit", hour12: false, timeZone: "Asia/Kolkata" });
    } catch (err) {
      return;
    }
    function tick() {
      var t = fmt.format(new Date());
      els.forEach(function (el) { el.textContent = t; });
    }
    tick();
    setInterval(tick, 20000);
  }

  /* ======================================================================
     Lightbox — zoom (wheel / pinch / click / buttons), pan, swipe, keys
     Lightbox.open([{ src, caption }], startIndex)
     ====================================================================== */
  var Lightbox = (function () {
    var el, stage, img, countEl, capEl, spin, msg, btnPrev, btnNext, btnClose;
    var items = [];
    var index = 0;
    var isOpen = false;
    var lastFocus = null;
    var loadToken = 0;

    var scale = 1, tx = 0, ty = 0;
    var MIN = 1, MAX = 6;
    var pointers = new Map();
    var gesture = null;

    function build() {
      if (el) return;
      el = doc.createElement("div");
      el.className = "lb";
      el.setAttribute("role", "dialog");
      el.setAttribute("aria-modal", "true");
      el.setAttribute("aria-label", "Image viewer");
      el.setAttribute("inert", "");
      el.innerHTML =
        '<div class="lb-bar">' +
          '<span class="lb-count"></span>' +
          '<span class="lb-cap"></span>' +
          '<div class="lb-tools">' +
            '<button class="lb-btn lb-zoom" type="button" data-act="out" aria-label="Zoom out">' + ICONS.minus + "</button>" +
            '<button class="lb-btn lb-zoom" type="button" data-act="in" aria-label="Zoom in">' + ICONS.plus + "</button>" +
            '<button class="lb-btn" type="button" data-act="close" aria-label="Close viewer">' + ICONS.close + "</button>" +
          "</div>" +
        "</div>" +
        '<div class="lb-stage">' +
          '<img class="lb-img" alt="" draggable="false" referrerpolicy="no-referrer">' +
          '<div class="lb-spin" hidden></div>' +
          '<p class="lb-msg" hidden>This image could not be loaded.</p>' +
          '<button class="lb-btn lb-nav lb-prev" type="button" data-act="prev" aria-label="Previous image">' + ICONS.prev + "</button>" +
          '<button class="lb-btn lb-nav lb-next" type="button" data-act="next" aria-label="Next image">' + ICONS.next + "</button>" +
        "</div>";
      doc.body.appendChild(el);

      stage = el.querySelector(".lb-stage");
      img = el.querySelector(".lb-img");
      countEl = el.querySelector(".lb-count");
      capEl = el.querySelector(".lb-cap");
      spin = el.querySelector(".lb-spin");
      msg = el.querySelector(".lb-msg");
      btnPrev = el.querySelector(".lb-prev");
      btnNext = el.querySelector(".lb-next");
      btnClose = el.querySelector('[data-act="close"]');

      el.addEventListener("click", function (e) {
        var b = e.target.closest("[data-act]");
        if (!b) return;
        var act = b.getAttribute("data-act");
        if (act === "close") close();
        else if (act === "prev") go(-1);
        else if (act === "next") go(1);
        else if (act === "in") zoomCenter(1.6);
        else if (act === "out") zoomCenter(1 / 1.6);
      });

      stage.addEventListener("pointerdown", onDown);
      stage.addEventListener("pointermove", onMove);
      stage.addEventListener("pointerup", onUp);
      stage.addEventListener("pointercancel", onUp);
      stage.addEventListener("wheel", onWheel, { passive: false });
      doc.addEventListener("keydown", onKey);
      window.addEventListener("resize", function () {
        if (isOpen) { clampPan(); apply(); }
      });
    }

    function apply() {
      img.style.transform = "translate(" + tx + "px," + ty + "px) scale(" + scale + ")";
      img.classList.toggle("is-zoomed", scale > 1.01);
    }

    function reset() {
      scale = 1; tx = 0; ty = 0;
      apply();
    }

    function clampPan() {
      if (scale <= 1.001) { scale = 1; tx = 0; ty = 0; return; }
      var w = img.offsetWidth * scale;
      var h = img.offsetHeight * scale;
      var W = stage.clientWidth;
      var H = stage.clientHeight;
      var mx = Math.max(0, (w - W) / 2 + 40);
      var my = Math.max(0, (h - H) / 2 + 40);
      tx = Math.min(mx, Math.max(-mx, tx));
      ty = Math.min(my, Math.max(-my, ty));
    }

    // Zoom so that the screen point (cx, cy) stays under the cursor.
    function zoomTo(next, cx, cy) {
      next = Math.min(MAX, Math.max(MIN, next));
      var r = img.getBoundingClientRect();
      var ox = r.left + r.width / 2 - tx;
      var oy = r.top + r.height / 2 - ty;
      var k = next / scale;
      tx = (cx - ox) - k * ((cx - ox) - tx);
      ty = (cy - oy) - k * ((cy - oy) - ty);
      scale = next;
      clampPan();
      apply();
    }

    function zoomCenter(factor) {
      var r = stage.getBoundingClientRect();
      zoomTo(scale * factor, r.left + r.width / 2, r.top + r.height / 2);
    }

    function onWheel(e) {
      if (!isOpen) return;
      e.preventDefault();
      var dy = e.deltaY * (e.deltaMode === 1 ? 16 : 1);
      zoomTo(scale * Math.exp(-dy * 0.0016), e.clientX, e.clientY);
    }

    function dist(a, b) { return Math.hypot(a.x - b.x, a.y - b.y); }

    function onDown(e) {
      if (e.target.closest(".lb-btn")) return;
      if (e.pointerType === "mouse" && e.button !== 0) return;
      try { stage.setPointerCapture(e.pointerId); } catch (err) { /* ignore */ }
      pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (pointers.size === 1) {
        gesture = {
          type: scale > 1.01 ? "pan" : "swipe",
          sx: e.clientX, sy: e.clientY, tx0: tx, ty0: ty,
          moved: false, onImg: e.target === img
        };
      } else if (pointers.size === 2) {
        var p = Array.from(pointers.values());
        gesture = { type: "pinch", d0: dist(p[0], p[1]) || 1, s0: scale, moved: true };
      }
      img.classList.add("is-dragging");
    }

    function onMove(e) {
      if (!pointers.has(e.pointerId) || !gesture) return;
      pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (gesture.type === "pinch" && pointers.size >= 2) {
        var p = Array.from(pointers.values());
        var mid = { x: (p[0].x + p[1].x) / 2, y: (p[0].y + p[1].y) / 2 };
        zoomTo(gesture.s0 * (dist(p[0], p[1]) / gesture.d0), mid.x, mid.y);
        return;
      }
      var dx = e.clientX - gesture.sx;
      var dy = e.clientY - gesture.sy;
      if (Math.abs(dx) > 5 || Math.abs(dy) > 5) gesture.moved = true;
      if (gesture.type === "pan") {
        tx = gesture.tx0 + dx;
        ty = gesture.ty0 + dy;
        apply();
      } else if (gesture.type === "swipe" && items.length > 1) {
        tx = dx * 0.5;
        apply();
      }
    }

    function onUp(e) {
      if (!pointers.has(e.pointerId)) return;
      pointers.delete(e.pointerId);
      var g = gesture;
      if (pointers.size === 1 && g && g.type === "pinch") {
        // One finger left after a pinch: continue as a pan.
        var p = Array.from(pointers.values())[0];
        gesture = { type: "pan", sx: p.x, sy: p.y, tx0: tx, ty0: ty, moved: true };
        return;
      }
      if (pointers.size > 0) return;
      gesture = null;
      img.classList.remove("is-dragging");
      if (!g) return;

      if (g.type === "swipe") {
        var dx = e.clientX - g.sx;
        if (g.moved && items.length > 1 && Math.abs(dx) > 60 && Math.abs(dx) > Math.abs(e.clientY - g.sy)) {
          go(dx < 0 ? 1 : -1);
          return;
        }
        tx = 0; ty = 0; apply();
      }
      if (g.type === "pan" || g.type === "pinch") { clampPan(); apply(); }

      if (!g.moved && e.type === "pointerup") {
        if (g.onImg) {
          if (scale > 1.01) reset();
          else zoomTo(2.5, e.clientX, e.clientY);
        } else if (e.target === stage) {
          close();
        }
      }
    }

    function onKey(e) {
      if (!isOpen) return;
      if (e.key === "Escape") { e.preventDefault(); close(); }
      else if (e.key === "ArrowRight") { e.preventDefault(); go(1); }
      else if (e.key === "ArrowLeft") { e.preventDefault(); go(-1); }
      else if (e.key === "+" || e.key === "=") { e.preventDefault(); zoomCenter(1.6); }
      else if (e.key === "-" || e.key === "_") { e.preventDefault(); zoomCenter(1 / 1.6); }
      else if (e.key === "0") { e.preventDefault(); reset(); }
      else if (e.key === "Tab") {
        var focusables = Array.prototype.filter.call(el.querySelectorAll("button"), function (b) {
          return !b.hidden && b.offsetParent !== null;
        });
        if (!focusables.length) return;
        var first = focusables[0];
        var last = focusables[focusables.length - 1];
        if (e.shiftKey && doc.activeElement === first) { e.preventDefault(); last.focus(); }
        else if (!e.shiftKey && doc.activeElement === last) { e.preventDefault(); first.focus(); }
        else if (!el.contains(doc.activeElement)) { e.preventDefault(); first.focus(); }
      }
    }

    function show() {
      var it = items[index] || {};
      reset();
      countEl.textContent = pad(index + 1) + " / " + pad(items.length);
      capEl.textContent = it.caption || "";
      btnPrev.hidden = btnNext.hidden = items.length < 2;
      msg.hidden = true;

      var token = ++loadToken;
      var abs;
      try { abs = new URL(it.src, location.href).href; } catch (err) { abs = it.src; }
      img.alt = "";

      function done(ok) {
        if (token !== loadToken) return;
        img.alt = it.caption || "Enlarged image";
        spin.hidden = true;
        img.classList.remove("is-loading");
        msg.hidden = ok;
      }

      if (img.src === abs && img.complete && img.naturalWidth) {
        done(true);
      } else {
        // Drop the previous picture at once so it never lingers while the next one loads.
        img.classList.add("is-loading", "is-dragging");
        img.removeAttribute("src");
        void img.offsetWidth;
        img.classList.remove("is-dragging");
        spin.hidden = false;
        img.onload = function () { done(true); };
        img.onerror = function () { done(false); };
        img.src = it.src;
      }

      // Warm the neighbours so next / previous feel instant.
      [index + 1, index - 1].forEach(function (i) {
        var n = items[(i + items.length) % items.length];
        if (n && n.src) { var pre = new Image(); pre.src = n.src; }
      });
    }

    function go(step) {
      if (items.length < 2) return;
      index = (index + step + items.length) % items.length;
      show();
    }

    function open(list, start) {
      if (!list || !list.length) return;
      build();
      items = list;
      index = Math.min(Math.max(0, start || 0), list.length - 1);
      lastFocus = doc.activeElement;
      isOpen = true;
      el.removeAttribute("inert");
      el.classList.add("is-open");
      root.classList.add("lb-lock");
      show();
      btnClose.focus({ preventScroll: true });
    }

    function close() {
      if (!isOpen) return;
      isOpen = false;
      pointers.clear();
      gesture = null;
      el.classList.remove("is-open");
      el.setAttribute("inert", "");
      root.classList.remove("lb-lock");
      if (lastFocus && lastFocus.focus) lastFocus.focus({ preventScroll: true });
    }

    return { open: open, close: close };
  })();

  /* ---------- Boot ---------- */
  function boot() {
    onScroll();
    buildMenu();
    scrollSpy();
    fillYear();
    startClock();
    reveal();
  }

  if (doc.readyState === "loading") doc.addEventListener("DOMContentLoaded", boot);
  else boot();

  window.CV = {
    esc: esc,
    pad: pad,
    hiRes: hiRes,
    isExternal: isExternal,
    fetchJSON: fetchJSON,
    reveal: reveal,
    icons: ICONS,
    reduceMotion: reduceMotion,
    Lightbox: Lightbox
  };
})();

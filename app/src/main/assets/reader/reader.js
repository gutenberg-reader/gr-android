// Injected into every chapter. Talks to the app through window.ReaderBridge.
//
// Two layouts, chosen by the injected stylesheet:
//  - scroll: one long column; the window scrolls vertically.
//  - paged:  CSS columns on <body>, which is one screen in size and clips the rest. One
//            "spread" (1 or 2 pages) is exactly one screen wide; pages turn by scrolling the
//            body sideways one screen at a time.
// Taps turn pages instantly (the app calls R.page); finger swipes slide the page.
(function () {
  if (window.__reader) return;
  var R = {};
  window.__reader = R;

  function bridge() { return window.ReaderBridge; }
  function body() { return document.body || document.documentElement; }
  function scroller() { return document.scrollingElement || document.documentElement; }

  function paged() {
    var count = getComputedStyle(body()).columnCount;
    return !!count && count !== 'auto';
  }
  R.paged = paged;

  // --- scroll layout -----------------------------------------------------------------
  function maxScrollY() { return Math.max(0, scroller().scrollHeight - window.innerHeight); }

  // --- paged layout ------------------------------------------------------------------
  function spreadWidth() { return Math.max(1, body().clientWidth); }
  // Pages are counted from where the text ends, not from the scroll width, which the filler
  // columns below extend.
  function pageCount() {
    if (!ensureEndElements()) return 1;
    return Math.max(1, Math.ceil(textColumns() / columnsPerSpread()));
  }
  function offset() { return body().scrollLeft; }
  function setOffset(x) { body().scrollLeft = x; }
  function maxOffset() { return (pageCount() - 1) * spreadWidth(); }
  function currentPage() {
    return Math.min(pageCount() - 1, Math.max(0, Math.round(offset() / spreadWidth())));
  }
  function goToPage(page) { setOffset(Math.max(0, Math.min(pageCount() - 1, page)) * spreadWidth()); }
  function pageHeight() {
    var style = getComputedStyle(body());
    return body().clientHeight - parseFloat(style.paddingTop) - parseFloat(style.paddingBottom);
  }

  // Images can't be split across pages. <img> is capped by CSS; cover SVGs collapse under
  // any CSS height limit, so in paged mode shrink their width until they fit the page.
  function fitTallMedia() {
    var svgs = document.getElementsByTagNameNS('http://www.w3.org/2000/svg', 'svg');
    var limit = paged() ? pageHeight() : 0;
    for (var i = 0; i < svgs.length; i++) {
      var svg = svgs[i];
      if (svg.ownerSVGElement) continue; // only outermost <svg>
      svg.style.removeProperty('width');
      if (!limit) continue;
      var box = svg.getBoundingClientRect();
      if (box.height > limit && box.height > 0) {
        svg.style.width = Math.floor(box.width * limit / box.height) + 'px';
      }
    }
  }

  // The end of the text, and empty "filler" columns after it. The browser only scrolls as far
  // as the last column of text: with two pages to a screen, a chapter whose text ends on the
  // left-hand page could only be scrolled half a screen into its last spread, which then
  // showed the previous right-hand page again. (WebKit, in the iOS app, also leaves the body's
  // right padding out.) Fillers complete the last spread and add one column beyond it, so every
  // spread scrolls exactly into place. The zero-height marker before them separates the book's
  // content from them.
  var XHTML = 'http://www.w3.org/1999/xhtml';
  var endMarker = null, fillers = [];
  var BLANK = 'height:1px !important;margin:0 !important;padding:0 !important;border:0 !important;' +
    'break-before:column !important;-webkit-column-break-before:always !important;';

  function ensureEndElements() {
    var b = document.body;
    if (!b) return false;
    if (!endMarker) {
      endMarker = document.createElementNS(XHTML, 'div');
      endMarker.id = 'gr-end';
      endMarker.style.cssText = 'display:block !important;height:0 !important;margin:0 !important;padding:0 !important;border:0 !important;';
      for (var i = 0; i < 2; i++) {
        var filler = document.createElementNS(XHTML, 'div');
        filler.id = 'gr-filler-' + i;
        filler.setAttribute('aria-hidden', 'true');
        filler.style.cssText = 'display:none !important;' + BLANK;
        fillers.push(filler);
      }
    }
    if (b.lastChild !== fillers[fillers.length - 1]) {
      b.appendChild(endMarker);
      fillers.forEach(function (f) { b.appendChild(f); });
    }
    return true;
  }

  function columnsPerSpread() { return parseInt(getComputedStyle(body()).columnCount, 10) || 1; }

  /**
   * How many columns (pages) the text fills, in the paged layouts: up to the right edge of the
   * last thing in the chapter that has a box. Not the marker's own position: when the last
   * paragraph ends at the bottom of a column, its bottom margin pushes the marker into the
   * next one, which would count an empty page.
   */
  function textColumns() {
    var b = body();
    var right = null;
    for (var node = endMarker.previousSibling; node && right === null; node = node.previousSibling) {
      var rects = null;
      if (node.nodeType === 1) {
        rects = node.getClientRects();
      } else if (node.nodeType === 3 && node.data.trim()) {
        var range = document.createRange();
        range.selectNodeContents(node);
        rects = range.getClientRects();
      }
      if (!rects) continue;
      for (var i = 0; i < rects.length; i++) {
        var r = rects[i];
        if ((r.width > 0 || r.height > 0) && (right === null || r.right > right)) right = r.right;
      }
    }
    if (right === null) return 1;
    var stride = spreadWidth() / columnsPerSpread(); // one page and one gap
    var x = right - 1 - b.getBoundingClientRect().left + offset() - parseFloat(getComputedStyle(b).paddingLeft);
    return Math.max(0, Math.floor(x / stride)) + 1;
  }

  function balanceColumns() {
    if (!ensureEndElements()) return;
    var needed = 0;
    if (paged()) {
      var perSpread = columnsPerSpread(), used = textColumns();
      needed = Math.min(fillers.length, Math.ceil(used / perSpread) * perSpread - used + 1);
    }
    fillers.forEach(function (f, i) {
      var display = i < needed ? 'block' : 'none';
      if (f.style.getPropertyValue('display') !== display) f.style.setProperty('display', display, 'important');
    });
  }

  // --- position ----------------------------------------------------------------------
  R.fraction = function () {
    if (paged()) {
      var n = pageCount();
      return n > 1 ? currentPage() / (n - 1) : 1;
    }
    var max = maxScrollY();
    return max > 0 ? Math.min(1, Math.max(0, window.scrollY / max)) : 1;
  };

  R.atEnd = function () {
    return paged() ? currentPage() >= pageCount() - 1 : window.scrollY >= maxScrollY() - 2;
  };

  /** Last reported position, used to come back to the same place after any re-layout. */
  R.lastFraction = 0;

  R.report = function () {
    balanceColumns();
    var f = R.fraction();
    R.lastFraction = f;
    var b = bridge();
    if (!b) return;
    if (paged()) b.onScroll(f, R.atEnd(), currentPage() + 1, pageCount());
    else b.onScroll(f, R.atEnd(), 0, 0);
  };

  R.scrollToFraction = function (f) {
    stopSlide();
    setOverscroll(0);
    fitTallMedia();
    balanceColumns();
    if (paged()) {
      window.scrollTo(0, 0);
      goToPage(Math.round(f * (pageCount() - 1)));
    } else {
      setOffset(0);
      window.scrollTo(0, Math.round(maxScrollY() * f));
    }
    R.report();
  };

  /** Back to the last reported position, e.g. after the text size changed. */
  R.restoreLast = function () { R.scrollToFraction(R.lastFraction); };

  // Forward (dir = 1) or back (dir = -1) one page, or one screen when scrolling. Instant:
  // this is what taps use. Returns false when already at that end of the chapter.
  R.page = function (dir) {
    stopSlide();
    setOverscroll(0);
    if (paged()) {
      var next = currentPage() + dir;
      if (next < 0 || next >= pageCount()) { R.report(); return false; }
      goToPage(next);
      R.report();
      return true;
    }
    var before = window.scrollY;
    window.scrollBy(0, dir * Math.max(1, window.innerHeight - 48));
    var moved = Math.abs(window.scrollY - before) > 1;
    R.report();
    return moved;
  };

  // Switching theme, font or layout keeps the reader on the same part of the chapter.
  R.setStyle = function (css) {
    var keep = R.lastFraction;
    var style = document.getElementById('gr-reader-style');
    if (!style) {
      style = document.createElementNS(XHTML, 'style');
      style.id = 'gr-reader-style';
      (document.head || document.documentElement).appendChild(style);
    }
    style.textContent = css;
    requestAnimationFrame(function () { R.scrollToFraction(keep); });
  };

  // --- finger swipes slide the page (paged layout) -----------------------------------
  // The page follows the finger and slides into place on release. Swiping past the first
  // or last page stretches it a little, then asks the app for the other chapter.
  var drag = null;        // the swipe in progress
  var animation = 0;      // requestAnimationFrame id of a running slide
  var overscroll = 0;     // px the page is stretched past a chapter edge

  function setOverscroll(px) {
    if (px === overscroll) return;
    overscroll = px;
    body().style.transform = px ? 'translateX(' + px + 'px)' : '';
  }

  function stopSlide() {
    if (animation) { cancelAnimationFrame(animation); animation = 0; }
  }

  function slideTo(targetX, onDone) {
    stopSlide();
    var fromX = offset(), distance = targetX - fromX, fromOver = overscroll;
    var duration = 160 + 200 * Math.min(1, Math.abs(distance) / spreadWidth());
    var start = null;
    function step(now) {
      if (start === null) start = now;
      var p = Math.min(1, (now - start) / duration);
      var eased = 1 - Math.pow(1 - p, 3); // ease-out
      setOffset(fromX + distance * eased);
      setOverscroll(fromOver * (1 - eased));
      if (p < 1) { animation = requestAnimationFrame(step); return; }
      animation = 0;
      setOverscroll(0);
      R.report();
      if (onDone) onDone();
    }
    animation = requestAnimationFrame(step);
  }

  document.addEventListener('touchstart', function (e) {
    if (!paged() || e.touches.length !== 1) { drag = null; return; }
    stopSlide();
    var page = currentPage();
    drag = {
      x: e.touches[0].clientX, y: e.touches[0].clientY,
      page: page, base: page * spreadWidth(),
      horizontal: null, samples: [],
    };
  }, { passive: true });

  document.addEventListener('touchmove', function (e) {
    if (!drag || e.touches.length !== 1) return;
    var t = e.touches[0];
    var dx = t.clientX - drag.x, dy = t.clientY - drag.y;
    if (drag.horizontal === null) {
      if (Math.abs(dx) < 10 && Math.abs(dy) < 10) return;
      drag.horizontal = Math.abs(dx) > Math.abs(dy);
      var b = bridge();
      if (drag.horizontal && b) b.onSwipe(0); // a page is being slid: hide the app's controls
    }
    if (!drag.horizontal) return;
    var wanted = drag.base - dx;
    var clamped = Math.max(0, Math.min(maxOffset(), wanted));
    setOffset(clamped);
    setOverscroll(-(wanted - clamped) * 0.35); // resistance past the chapter edges
    drag.samples.push([e.timeStamp, t.clientX]);
    if (drag.samples.length > 6) drag.samples.shift();
  }, { passive: true });

  function endDrag(e, cancelled) {
    var d = drag;
    drag = null;
    if (!d || !d.horizontal) return;
    var x = e.changedTouches.length ? e.changedTouches[0].clientX : d.x;
    var dx = x - d.x;
    var velocity = 0; // px per ms over the last few moves, so quick flicks count
    if (d.samples.length > 1) {
      var first = d.samples[0], last = d.samples[d.samples.length - 1];
      if (last[0] > first[0]) velocity = (last[1] - first[1]) / (last[0] - first[0]);
    }
    var dir = 0;
    if (!cancelled) {
      if (dx < -0.2 * spreadWidth() || velocity < -0.4) dir = 1;
      else if (dx > 0.2 * spreadWidth() || velocity > 0.4) dir = -1;
    }
    var next = d.page + dir;
    if (dir !== 0 && next >= 0 && next < pageCount()) {
      slideTo(next * spreadWidth());
    } else if (dir !== 0) {
      // Past the first/last page: spring back, then the app opens the other chapter.
      slideTo(d.base, function () { var b = bridge(); if (b) b.onSwipe(dir); });
    } else {
      slideTo(d.base); // not far enough: back to where it was
    }
  }
  document.addEventListener('touchend', function (e) { endDrag(e, false); }, { passive: true });
  document.addEventListener('touchcancel', function (e) { endDrag(e, true); }, { passive: true });

  // --- other events ------------------------------------------------------------------
  // Capture phase, so the body's own (paged) scrolling is heard as well as the window's.
  var scheduled = false;
  document.addEventListener('scroll', function () {
    if (scheduled) return;
    scheduled = true;
    setTimeout(function () { scheduled = false; R.report(); }, 150);
  }, { passive: true, capture: true });

  // Rotation or split-screen resizing: page breaks move, so go back to the same place.
  window.addEventListener('resize', function () {
    var keep = R.lastFraction;
    requestAnimationFrame(function () { R.scrollToFraction(keep); });
  });

  document.addEventListener('click', function (e) {
    for (var node = e.target; node && node !== document; node = node.parentNode) {
      if (node.nodeName && node.nodeName.toLowerCase() === 'a' && node.getAttribute('href')) return;
    }
    var selection = window.getSelection ? String(window.getSelection()) : '';
    if (selection.length > 0) return;
    var b = bridge();
    if (b) b.onTap(e.clientX / Math.max(1, window.innerWidth));
  }, false);
})();

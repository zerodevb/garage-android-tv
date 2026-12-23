/* Garage Player video on Android: the native side (Video.java) plays behind the page; this keeps the retries and state. */
var GP = window.GP || {};
(function () {
  'use strict';
  var listeners = {}, current = null, agent = '', retries = 0, retryTimer = null, stallTimer = null, paused = false, mode = 'fit', run = 0;
  var STALL_MS = 30000;
  function emit(name, arg) { if (listeners[name]) listeners[name](arg); }

  // A stream that stays on "Loading" for half a minute is stuck: start it again (counts as a retry).
  function watchStall(on) {
    clearTimeout(stallTimer);
    if (on) stallTimer = setTimeout(function () { if (current && !paused) retry(); }, STALL_MS);
  }
  function place(r) {
    var s = document.getElementById('av').style;
    s.left = r[0] + 'px'; s.top = r[1] + 'px'; s.width = r[2] + 'px'; s.height = r[3] + 'px';
    Native.place(r[0], r[1], r[2], r[3]);
  }
  function setPaused(on) { if (paused !== on) { paused = on; emit('paused', on); } }
  function pause() { if (!current || paused) return false; Native.pause(); setPaused(true); return true; }
  function resume() { if (!current || !paused) return false; Native.resume(); setPaused(false); return true; }
  function stop() {
    clearTimeout(retryTimer); watchStall(false);
    run++; current = null; setPaused(false); Native.stop();
  }
  function play(channel, ua) { stop(); current = channel; agent = ua || ''; retries = 0; open(); }
  function open() { emit('buffering', true); watchStall(true); Native.open(++run, current.url, agent); }

  // Live streams drop now and then: retry a few times with growing pauses, then report.
  function retry() {
    var ch = current;
    watchStall(false);
    if (!ch) return;
    run++; Native.stop();
    if (retries >= 3) { emit('failed', ch); emit('buffering', false); return; }
    retries++;
    emit('buffering', true);
    clearTimeout(retryTimer);
    retryTimer = setTimeout(function () { if (current === ch) open(); }, 1500 * retries);
  }
  // Called by the app; `id` tells a late event of an earlier channel apart.
  GP.native = function (id, name, arg) {
    if (id !== run || !current) return;
    if (name === 'playing') { retries = 0; watchStall(false); emit('playing', current); emit('buffering', false); }
    else if (name === 'buffering') { emit('buffering', arg); watchStall(arg); }
    else if (name === 'ended') retry();
    else if (name === 'size') emit('size', arg);
    else if (name === 'subtitle') emit('subtitle', arg);
  };
  GP.player = {
    available: true, play: play, stop: stop, pause: pause, resume: resume, paused: function () { return paused; }, place: place,
    setMode: function (m) { mode = m; Native.setMode(m); }, mode: function () { return mode; },
    tracks: function () { return current ? JSON.parse(Native.tracks()) : []; },
    selectTrack: function (t) { Native.selectTrack(t.index); },
    subtitlesOff: function () { Native.subtitlesOff(); emit('subtitle', ''); },
    current: function () { return current; }, on: function (name, fn) { listeners[name] = fn; }
  };
  window.GP = GP;

  // The remote's keys that Android keeps to itself arrive here with the codes app.js knows.
  GP.key = function (type, code, repeat) {
    var e = new KeyboardEvent(type, {bubbles: true, cancelable: true, repeat: repeat});
    Object.defineProperty(e, 'keyCode', {value: code});
    (document.activeElement || document.body).dispatchEvent(e);
  };
  document.addEventListener('focusin', function (e) { if (e.target.tagName === 'INPUT') Native.keyboard(true); });
  document.addEventListener('focusout', function (e) { if (e.target.tagName === 'INPUT') Native.keyboard(false); });

  // Tells the app where glass is showing, so it can put the blurred picture behind it (Frost.java).
  window.addEventListener('DOMContentLoaded', function () {
    var id = function (x) { return document.getElementById(x); }, sent = '';
    function glass() {
      var out = [], sheet = id('sheet'), panel = sheet.querySelector('.panel'), open = !!panel && sheet.classList.contains('show');
      function add(el, corner) { if (el && el.offsetWidth) { var r = el.getBoundingClientRect(); out.push(r.left, r.top, r.width, r.height, corner); } }
      document.body.classList.toggle('sheet-open', open);
      document.body.classList.toggle('sheet-mid', open && /pin|qr-panel/.test(panel.className));
      if (open) add(panel, 40);
      if (id('zap').classList.contains('show')) add(id('zap'), 40);
      if (!open && id('infobar').classList.contains('show')) add(id('infobar'), 34);
      var s = out.join(',');
      if (s !== sent) { sent = s; Native.glass(s); }
    }
    var see = new MutationObserver(glass);
    see.observe(id('sheet'), {attributes: true, childList: true});
    ['zap', 'infobar', 'watch'].forEach(function (x) { see.observe(id(x), {attributes: true, attributeFilter: ['class', 'hidden']}); });
    document.addEventListener('visibilitychange', function () { sent = ''; if (!document.hidden) glass(); });
    glass();   // the first-run menu may already be open
  });
})();

<script>
/* MyCut Android bridge (injected by the app wrapper, not part of the web editor):
   WebView cannot download blob: URLs, so intercept a[download] clicks for
   blob:/data: URLs and stream the bytes to native code, which saves them
   via MediaStore (Movies/Pictures/Music/Downloads -> MyCut folder). */
(function () {
  if (!window.MyCutNative) return;
  var busy = false;
  function toast(msg) {
    var el = document.getElementById("__mycutSaveToast");
    if (!el) {
      el = document.createElement("div");
      el.id = "__mycutSaveToast";
      el.style.cssText = "position:fixed;left:50%;bottom:96px;transform:translateX(-50%);" +
        "background:rgba(20,20,26,.94);color:#fff;padding:10px 16px;border-radius:999px;" +
        "font:14px system-ui,sans-serif;z-index:2147483647;pointer-events:none;" +
        "box-shadow:0 4px 24px rgba(0,0,0,.5)";
      document.body.appendChild(el);
    }
    el.textContent = msg;
    el.style.display = "block";
    clearTimeout(el.__t);
    el.__t = setTimeout(function () { el.style.display = "none"; }, 3500);
  }
  window.__mycutSaveDone = function (ok, name) {
    busy = false;
    toast(ok ? ("Save ho gaya: " + name) : "Save nahi ho paya");
  };
  function bytesToBase64(bytes) {
    var bin = "", step = 0x8000;
    for (var i = 0; i < bytes.length; i += step) {
      bin += String.fromCharCode.apply(null, bytes.subarray(i, i + step));
    }
    return btoa(bin);
  }
  document.addEventListener("click", function (e) {
    var a = e.target && e.target.closest ? e.target.closest("a[download]") : null;
    if (!a) return;
    var href = a.href || "";
    if (href.indexOf("blob:") !== 0 && href.indexOf("data:") !== 0) return;
    e.preventDefault();
    e.stopPropagation();
    if (busy) { toast("Pehla save chal raha hai, ruko"); return; }
    busy = true;
    var name = a.getAttribute("download") || "mycut-export";
    toast("Save ho raha hai: " + name);
    fetch(href).then(function (r) { return r.blob(); }).then(function (blob) {
      var mime = blob.type || "application/octet-stream";
      return blob.arrayBuffer().then(function (buf) {
        var bytes = new Uint8Array(buf);
        window.MyCutNative.saveStart(name, mime);
        var CHUNK = 384 * 1024, offset = 0;
        (function next() {
          if (offset >= bytes.length) { window.MyCutNative.saveFinish(); return; }
          var slice = bytes.subarray(offset, offset + CHUNK);
          offset += slice.length;
          window.MyCutNative.saveChunk(bytesToBase64(slice));
          setTimeout(next, 0);
        })();
      });
    }).catch(function (err) {
      busy = false;
      try { window.MyCutNative.saveAbort(); } catch (_) {}
      toast("Save nahi ho paya: " + (err && err.message ? err.message : err));
    });
  }, true);
})();
</script>

#!/usr/bin/env python3
"""Copy exported MyCut HTML into app assets, injecting only the Android
download bridge script before </body>. Editor code is otherwise untouched."""
import pathlib

root = pathlib.Path(__file__).resolve().parent.parent
src = pathlib.Path.home() / "workspace/your_files/mycut-video-editor/mycut-video-editor.html"
bridge = (root / "tools/bridge.js").read_text(encoding="utf-8")
html = src.read_text(encoding="utf-8")
assert "</body>" in html, "exported HTML has no </body>"
assert "MyCutNative" not in html, "bridge already injected?"
out = html.replace("</body>", bridge + "\n</body>", 1)
dest = root / "app/src/main/assets/www/index.html"
dest.parent.mkdir(parents=True, exist_ok=True)
dest.write_text(out, encoding="utf-8")
print(f"index.html: {len(html)} -> {len(out)} bytes (bridge +{len(out)-len(html)})")

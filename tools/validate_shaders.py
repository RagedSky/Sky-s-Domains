#!/usr/bin/env python3
"""Validates every post shader with glslangValidator (apt: glslang-tools).

Minecraft's `#include <minecraft:globals.glsl>` is replaced by the vanilla block so the files
compile stand-alone. Usage: python3 tools/validate_shaders.py
"""
import os, re, subprocess, sys, tempfile

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'skysdomains', 'shaders')
GLOBALS = """
layout(std140) uniform Globals {
    ivec3 CameraBlockPos;
    float GlintAlpha;
    vec3 CameraOffset;
    float GameTime;
    vec2 ScreenSize;
    int MenuBlurRadius;
    int UseRgss;
};
"""

def main():
    failed = 0
    for dirpath, _, files in os.walk(ROOT):
        for name in sorted(files):
            if not name.endswith(('.fsh', '.vsh')):
                continue
            path = os.path.join(dirpath, name)
            src = open(path).read()
            src = re.sub(r'#include\s*<minecraft:globals.glsl>', GLOBALS, src)
            src = re.sub(r'#moj_import\s*<[^>]+>', '', src)
            stage = 'frag' if name.endswith('.fsh') else 'vert'
            with tempfile.NamedTemporaryFile('w', suffix='.' + stage, delete=False) as tmp:
                tmp.write(src)
            result = subprocess.run(['glslangValidator', '-S', stage, tmp.name], capture_output=True, text=True)
            os.unlink(tmp.name)
            ok = result.returncode == 0
            failed += 0 if ok else 1
            print(('OK   ' if ok else 'FAIL ') + os.path.relpath(path, ROOT))
            if not ok:
                print(result.stdout.strip())
    sys.exit(1 if failed else 0)

if __name__ == '__main__':
    main()

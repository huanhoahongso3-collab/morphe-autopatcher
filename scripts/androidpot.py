#!/usr/bin/env python3
"""Download an APK/XAPK from androidpot.net (direct arm64 downloads, no bot gate).

Resolves either an explicit --vcode or matches --version against the app's
page on androidpot.net, then streams /download/<vcode>/file?arch=arm64.
"""
import argparse, html, json, os, re, sys, urllib.error, urllib.parse, urllib.request

BASE = "https://androidpot.net"
UA = {
    "User-Agent": (
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 "
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    )
}


def fetch_text(url):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=30) as r:
        return r.read().decode("utf-8", "ignore"), r.url


def resolve_candidates(package, version, vcode, any_version):
    cands = []
    if vcode:
        cands.append(str(vcode))
    try:
        page, _ = fetch_text(f"{BASE}/apps/{urllib.parse.quote(package)}")
    except (urllib.error.URLError, TimeoutError, OSError) as e:
        print(f"androidpot: failed to load app page for {package}: {e}", flush=True)
        return cands

    entries = {}  # vcode -> label/version text
    # JSON-LD metadata (usually the newest version)
    for m in re.finditer(r"<script[^>]*type=[\"']application/ld\+json[\"'][^>]*>(.*?)</script>", page, re.S | re.I):
        try:
            data = json.loads(html.unescape(m.group(1)))
        except (ValueError, TypeError):
            continue
        objs = data if isinstance(data, list) else [data]
        for obj in objs:
            if not isinstance(obj, dict):
                continue
            install_url = str(obj.get("installUrl") or "")
            ver = str(obj.get("softwareVersion") or "")
            vm = re.search(rf"/apps/{re.escape(package)}/download/(\d+)", install_url)
            if vm:
                entries.setdefault(vm.group(1), ver)

    # Version links on the app page (with aria-label containing versionName)
    link_pat = re.compile(
        rf'<a\b[^>]*href=["\']/apps/{re.escape(package)}/download/(\d+)["\'][^>]*>',
        re.I,
    )
    for m in link_pat.finditer(page):
        code = m.group(1)
        tag = m.group(0)
        am = re.search(r'aria-label=["\']([^"\']+)["\']', tag, re.I)
        label = html.unescape(am.group(1)) if am else ""
        if label:
            entries[code] = label
        else:
            entries.setdefault(code, "")

    if not entries:
        print(f"androidpot: no versions found on page for {package}", flush=True)
        return cands

    if any_version or not version:
        # Newest first (highest numeric versionCode)
        for code in sorted(entries.keys(), key=lambda x: int(x), reverse=True):
            if code not in cands:
                cands.append(code)
        return cands

    ver_pat = re.compile(rf"(?<![\d.]){re.escape(version)}(?![\d.])")
    matched = [code for code, label in entries.items() if label and ver_pat.search(label)]
    for code in sorted(matched, key=lambda x: int(x), reverse=True):
        if code not in cands:
            cands.append(code)
    if not cands:
        sample = ", ".join(f"{c} ({l[:40]})" for c, l in list(entries.items())[:5])
        print(f"androidpot: wanted {version}, available: {sample}", flush=True)
    return cands


def _pick_filename(headers, final_url, package, code):
    cd = headers.get("Content-Disposition") or ""
    m = re.search(r'filename\*?=(?:UTF-8\'\')?["\']?([^"\';]+)', cd, re.I)
    if m:
        name = os.path.basename(urllib.parse.unquote(m.group(1).strip()))
        if name:
            return name
    path_name = os.path.basename(urllib.parse.urlparse(final_url).path)
    if path_name.lower().endswith((".apk", ".xapk", ".apks", ".apkm")):
        return path_name
    return f"{package}-{code}.xapk"


def download_code(package, code, out_dir):
    urls = [
        f"{BASE}/apps/{urllib.parse.quote(package)}/download/{code}/file?arch=arm64",
        f"{BASE}/apps/{urllib.parse.quote(package)}/download/{code}/file",
    ]
    os.makedirs(out_dir, exist_ok=True)
    last_err = None
    for url in urls:
        print(f"androidpot: trying {url}", flush=True)
        dest = None
        try:
            req = urllib.request.Request(url, headers=UA)
            with urllib.request.urlopen(req, timeout=120) as r:
                if r.status != 200:
                    last_err = f"HTTP {r.status}"
                    continue
                fname = _pick_filename(r.headers, r.url, package, code)
                dest = os.path.join(out_dir, fname)
                with open(dest, "wb") as o:
                    while True:
                        chunk = r.read(1 << 20)
                        if not chunk:
                            break
                        o.write(chunk)
            if os.path.getsize(dest) < 4:
                os.remove(dest)
                last_err = "empty file"
                continue
            with open(dest, "rb") as f:
                magic = f.read(2)
            if magic != b"PK":
                os.remove(dest)
                last_err = f"not a valid zip/apk (magic={magic!r})"
                continue
            print("saved", dest, flush=True)
            return dest
        except Exception as e:
            last_err = str(e)
            if dest and os.path.exists(dest):
                try:
                    os.remove(dest)
                except OSError:
                    pass
    print(f"androidpot: failed for {package} ({code}): {last_err}", flush=True)
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("package")
    ap.add_argument("--version", default="")
    ap.add_argument("--vcode", default="")
    ap.add_argument("--any-version", action="store_true")
    ap.add_argument("--out", required=True)
    a = ap.parse_args()

    cands = resolve_candidates(a.package, a.version, a.vcode, a.any_version)
    if not cands:
        sys.exit(f"androidpot: no matching version for {a.package} ({a.version or a.vcode or 'latest'})")
    for code in cands:
        if download_code(a.package, code, a.out):
            return
    sys.exit(f"androidpot: all candidates failed for {a.package}: {', '.join(cands)}")


if __name__ == "__main__":
    main()

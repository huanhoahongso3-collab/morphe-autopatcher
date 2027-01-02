#!/usr/bin/env python3
"""Build one patched app: resolve version -> download stock APK -> patch -> sign.

Writes <out>/status.json  ({"status": "built"|"skipped"|"failed", ...})
and, when built, <out>/<asset>.apk + <out>/meta.json.
"""
import argparse, fnmatch, glob, hashlib, json, os, re, shutil, subprocess, sys, time, urllib.parse, urllib.request, zipfile
from pathlib import Path

UA = "morphe-autopatcher/1.0"


def _forge_host_repo(repo):
    """Return (host, 'owner/name') for non-GitHub Forgejo/Codeberg repos, else None."""
    r = repo.strip().rstrip("/")
    if r.startswith("https://") or r.startswith("http://"):
        parsed = urllib.parse.urlparse(r)
        host = parsed.netloc
        slug = parsed.path.strip("/")
        if host and host != "github.com":
            return host, slug
        return None
    parts = r.split("/", 1)
    if len(parts) == 2 and "." in parts[0] and parts[0] != "github.com":
        return parts[0], parts[1]
    return None


def _forge_get_json(url):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read())


def run(cmd, **kw):
    print("+", " ".join(map(str, cmd)), flush=True)
    return subprocess.run(cmd, check=True, text=True, **kw)


def gh_tag(repo):
    forge = _forge_host_repo(repo)
    if forge:
        host, slug = forge
        rels = _forge_get_json(f"https://{host}/api/v1/repos/{slug}/releases?limit=10")
        if not rels:
            raise SystemExit(f"no releases found in {repo}")
        stable = [x for x in rels if not x.get("draft") and not x.get("prerelease")]
        return (stable[0] if stable else rels[0])["tag_name"].strip()
    out = subprocess.check_output(["gh", "release", "view", "-R", repo, "--json", "tagName", "-q", ".tagName"], text=True)
    return out.strip()


def gh_download(repo, pattern, dest, tag=None):
    forge = _forge_host_repo(repo)
    if forge:
        host, slug = forge
        Path(dest).mkdir(parents=True, exist_ok=True)
        if tag:
            rel = _forge_get_json(f"https://{host}/api/v1/repos/{slug}/releases/tags/{urllib.parse.quote(tag)}")
        else:
            rels = _forge_get_json(f"https://{host}/api/v1/repos/{slug}/releases?limit=10")
            if not rels:
                raise SystemExit(f"no releases found in {repo}")
            stable = [x for x in rels if not x.get("draft") and not x.get("prerelease")]
            rel = stable[0] if stable else rels[0]
        matches = [a for a in rel.get("assets", []) if fnmatch.fnmatch(a["name"], pattern)]
        if not matches:
            raise SystemExit(f"no asset {pattern} in {repo} ({rel.get('tag_name')})")
        asset = sorted(matches, key=lambda x: x["name"])[-1]
        out_path = Path(dest) / asset["name"]
        print(f"+ download {asset['browser_download_url']} -> {out_path}", flush=True)
        req = urllib.request.Request(asset["browser_download_url"], headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=120) as r, open(out_path, "wb") as o:
            shutil.copyfileobj(r, o)
        return str(out_path)
    cmd = ["gh", "release", "download", "-R", repo, "--pattern", pattern, "--dir", str(dest), "--clobber"]
    if tag:
        cmd.insert(3, tag)
    run(cmd)
    files = sorted(glob.glob(str(Path(dest) / pattern)))
    if not files:
        raise SystemExit(f"no asset {pattern} in {repo}")
    return files[-1]


def vkey(v):
    return tuple(int(x) for x in re.findall(r"\d+", v))


def supported_versions(cli_jar, bundle, package):
    out = subprocess.check_output(
        ["java", "-jar", cli_jar, "list-versions", "--patches", bundle, "-f", package], text=True)
    print(out)
    found = {}
    for m in re.finditer(r"(\d+(?:\.\d+){2,})\s*\[versionCodes:([^\]]*)\]", out):
        code = re.search(r"ARM64_V8A=(\d+)", m.group(2)) or re.search(r"=(\d+)", m.group(2))
        found[m.group(1)] = code.group(1) if code else ""
    for v in re.findall(r"\d+(?:\.\d+){2,}", out):
        found.setdefault(v, "")
    if not found:
        raise SystemExit("could not determine supported versions from list-versions output")
    return [(v, found[v]) for v in sorted(found, key=vkey, reverse=True)]


def _fresh(dl):
    shutil.rmtree(dl, ignore_errors=True)
    dl.mkdir(parents=True, exist_ok=True)


def _first_file(dl, prefix=""):
    found = [p for p in glob.glob(str(dl / (prefix + "*"))) if os.path.isfile(p)]
    return found[0] if found else None


STOCK_CACHE = Path(os.environ.get("STOCK_CACHE", "stock-cache"))


def _purge_stock_cache(app_id):
    for old in glob.glob(str(STOCK_CACHE / f"{app_id}-*")):
        try:
            os.remove(old)
        except OSError:
            pass
    Path("stock-cache.changed").write_text("1")   # marker outside the cache: tells the workflow to save a new cache


def _is_valid_zip(path):
    try:
        if os.path.getsize(path) <= 0:
            return False
        with zipfile.ZipFile(path) as z:
            return bool(z.namelist()) and z.testzip() is None
    except (OSError, zipfile.BadZipFile, RuntimeError):
        return False


def _format_opt(val):
    if isinstance(val, bool):
        return "true" if val else "false"
    if isinstance(val, list):
        return "[" + ",".join(str(v) for v in val) + "]"
    return str(val)


def build_patch_selection_args(app):
    opts_by_patch = app.get("options") or {}
    args = []
    for name in app.get("enable", []):
        args += ["-e", name]
        for k, v in (opts_by_patch.get(name) or {}).items():
            args += ["-O", f"{k}={_format_opt(v)}"]
    for name in app.get("disable", []):
        args += ["-d", name]
    return args


def build_lspatch_cmd(lspatch_jar, stock_apk, module_apk, out_dir, sigbypass_lv=0):
    return [
        "java", "-jar", lspatch_jar,
        stock_apk,
        "-l", str(sigbypass_lv),
        "-m", module_apk,
        "-o", str(out_dir),
        "-f",
        "-k",
        os.environ["KEYSTORE_PATH"],
        os.environ["KEYSTORE_PASSWORD"],
        os.environ["KEY_ALIAS"],
        os.environ["KEY_PASSWORD"],
    ]


def download_stock(app, version, vcode, work, dl_tools):
    """Reuse a cached base APK for this exact version, else download (and cache) it."""
    if not version:
        return _download_stock(app, version, vcode, work, dl_tools)
    for p in glob.glob(str(STOCK_CACHE / f"{app['id']}-{version}.*")):
        if _is_valid_zip(p):
            print(f"stock cache hit: {p}", flush=True)
            return p, "cache"
        print(f"::warning::corrupt stock cache {p}, deleting and re-downloading", flush=True)
        _purge_stock_cache(app["id"])
    path, provider = _download_stock(app, version, vcode, work, dl_tools)
    STOCK_CACHE.mkdir(parents=True, exist_ok=True)
    _purge_stock_cache(app["id"])   # keep one version per app
    ext = os.path.splitext(path)[1] or ".apk"
    shutil.copy(path, STOCK_CACHE / f"{app['id']}-{version}{ext}")
    Path("stock-cache.changed").write_text("1")   # marker outside the cache: tells the workflow to save a new cache
    return path, provider


def _download_stock(app, version, vcode, work, dl_tools):
    """Try sources in order; Google Play (gplaydl) first, then APKMirror and other stores as fallbacks."""
    dl = Path(work) / "dl"
    errors = []

    def attempt(label, cmd, prefix="", timeout=90):
        _fresh(dl)
        try:
            run(cmd, timeout=timeout)
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired, OSError) as e:
            errors.append(f"{label}: {e}")
            return None
        return _first_file(dl, prefix)

    # 1) Google Play via gplaydl (needs GPLAYDL_API_KEY).
    #    Uses exact versionCode when known (bundle or config version_codes), otherwise downloads
    #    the current Play Store build and verifies versionName matches the wanted version.
    if os.environ.get("GPLAYDL_API_KEY"):
        code0 = vcode or app.get("version_codes", {}).get(version)
        cmd = ["gplaydl", "download", app["package"], "-a", "arm64", "--no-extras", "-o", str(dl)]
        if code0:
            cmd += ["-v", str(code0)]
        if app.get("locale"):
            cmd += ["-l", app["locale"]]
        _fresh(dl)
        try:
            run(cmd, timeout=180)
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired, OSError) as e:
            errors.append(f"gplaydl {code0 or version}: {e}")
        else:
            parts = sorted(glob.glob(str(dl / "*.apk")))
            if parts:
                try:
                    _, got_code, got_name = badging(max(parts, key=os.path.getsize))
                except Exception as e:  # aapt2 problem: do not trust it
                    errors.append(f"gplaydl {code0 or version}: cannot read version ({e})")
                else:
                    ok = (got_code == int(code0)) if code0 else (app.get("any_version") or got_name == version)
                    if not ok:
                        errors.append(f"gplaydl: downloaded {got_name} ({got_code}), wanted {version}" + (f" ({code0})" if code0 else ""))
                    else:
                        bundle = dl / f"{app['id']}-gplay.apks"
                        with zipfile.ZipFile(bundle, "w") as z:
                            for p in parts:
                                z.write(p, os.path.basename(p))
                        for p in parts:
                            os.remove(p)
                        return str(bundle), "googleplay"

    code0 = vcode or app.get("version_codes", {}).get(version)

    # 1b) Google Play via goopdl (anonymous Aurora Store dispenser, no credentials needed)
    if shutil.which("goopdl"):
        cands = [str(code0)] if code0 else ([version] if version else []) + ([""] if app.get("any_version") else [])
        raw_country = app.get("country")
        if isinstance(raw_country, list):
            countries = [c for c in raw_country if c] + [None]
        elif raw_country:
            countries = [raw_country, None]
        else:
            countries = [None]
        for ver in cands:
            found_goopdl = None
            for country in countries:
                _fresh(dl)
                cmd = ["goopdl", "download", app["package"], "--splits", "-a", "arm64", "-o", str(dl)]
                if ver:
                    cmd += ["-v", ver]
                if country:
                    cmd += ["-c", country]
                if app.get("locale"):
                    cmd += ["-l", app["locale"]]
                try:
                    run(cmd, timeout=180)
                except (subprocess.CalledProcessError, subprocess.TimeoutExpired, OSError) as e:
                    errors.append(f"goopdl {ver or 'latest'}" + (f" ({country})" if country else "") + f": {e}")
                    continue
                parts = sorted(glob.glob(str(dl / "**" / "*.apk"), recursive=True))
                if not parts:
                    continue
                try:
                    _, got_code, got_name = badging(max(parts, key=os.path.getsize))
                except Exception as e:
                    errors.append(f"goopdl {ver or 'latest'}: cannot read version ({e})")
                    continue
                ok = (got_code == int(code0)) if code0 else (app.get("any_version") or got_name == version)
                if not ok:
                    errors.append(f"goopdl: downloaded {got_name} ({got_code}), wanted {version}" + (f" ({code0})" if code0 else ""))
                    continue
                if len(parts) == 1:
                    found_goopdl = parts[0]
                    break
                bundle = dl / f"{app['id']}-goopdl.apks"
                with zipfile.ZipFile(bundle, "w") as z:
                    for p in parts:
                        z.write(p, os.path.basename(p))
                for p in parts:
                    os.remove(p)
                found_goopdl = str(bundle)
                break
            if found_goopdl:
                return found_goopdl, "goopdl"

    # 1c) AndroidPot (androidpot.net, direct arm64 XAPK/APK downloads)
    f = attempt("androidpot", [sys.executable, str(Path(__file__).with_name("androidpot.py")), app["package"],
                               "--version", version, "--vcode", str(code0 or ""),
                               *(["--any-version"] if app.get("any_version") else []),
                               "--out", str(dl)], timeout=180)
    if f:
        return f, "androidpot"

    # 2) APKMirror, independent clients, normal requests, each retried (it fails at random)
    src = app["apkmirror"]
    for tool in ("apkmirror", "apkmirror_orig", "apkmirror_fork"):
        if not dl_tools.get(tool) or not os.path.exists(dl_tools[tool]):
            continue
        for typ in ("apk", "bundle"):
            for n in range(2):
                spec = {"options": {"outDir": str(dl), "overwrite": True},
                        "apps": [{"org": src["org"], "repo": src["repo"], "version": version,
                                  "outFile": app["id"], "type": typ,
                                  **({"arch": src["arch"]} if src.get("arch") else {})}]}
                cfg = Path(work) / f"{tool}.json"
                _fresh(dl)
                cfg.write_text(json.dumps(spec))
                f = attempt(f"{tool}/{typ}#{n}", [dl_tools[tool], str(cfg)], app["id"])
                if f:
                    return f, "apkmirror"
                time.sleep(5)

    # 2b) own minimal APKMirror client (logs the HTTP status of each step)
    f = attempt("apkm", [sys.executable, str(Path(__file__).with_name("apkm.py")), "--org", src["org"], "--repo", src["repo"],
                         "--release-prefix", src.get("release", ""), "--version", version, "--min-android", str(app.get("min_android", 0)), "--id", app["id"], "--out", str(dl)], app["id"])
    if f:
        return f, "apkmirror"

    # 2) Aptoide public API (exact version only, md5-verified)
    f = attempt("aptoide", [sys.executable, str(Path(__file__).with_name("aptoide.py")), app["package"],
                            "--version", version, "--out", str(dl)])
    if f:
        return f, "aptoide"

    # 2b) APKCombo (apkcombo.com), plain requests, SHA-256 checked, exact version only
    slug = (app.get("apkcombo") or {}).get("org")
    if slug:
        f = attempt("apkcombo", [sys.executable, str(Path(__file__).with_name("apkcombo.py")), app["package"],
                                 "--slug", slug, "--version", "" if app.get("any_version") else version, "--min-android", str(app.get("min_android", 0)),
                                 "--out", str(dl)])
        if f:
            return f, "apkcombo"

    # 2c) your own uploads: release 'stock-apks' with <id>-<version>.(apk|apkm|xapk|apks)
    repo = os.environ.get("GITHUB_REPOSITORY")
    if repo:
        for ext in ("apkm", "xapk", "apks", "apk"):
            f = attempt(f"stock-apks/{ext}", ["gh", "release", "download", "stock-apks", "-R", repo,
                                              "--pattern", f"{app['id']}-{version}.{ext}", "--dir", str(dl)])
            if f:
                return f, "stock-apks"

    # 3) Multiple stores via justapk
    for source in ("apkmirror", "apkcombo", "uptodown", "apk20", "fdroid"):
        for extra in (["-v", version], []):
            f = attempt(f"justapk/{source}{extra}",
                        ["justapk", "download", app["package"], "-s", source, "-o", str(dl), "--no-convert"] + extra)
            if f:
                return f, source

    # 4) APKPure via apkeep (needs acknowledge_dangers; only when the app config opts in)
    if app.get("allow_apkpure") and dl_tools.get("apkeep"):
        for spec in (f"{app['package']}@{version}",):
            f = attempt(f"apkeep/{spec}", [dl_tools["apkeep"], "-a", spec, "-d", "apk-pure",
                                          "-o", "acknowledge_dangers=true,arch=arm64-v8a", str(dl)])
            if f:
                return f, "apkpure"

    # 5) apkdgo multi-source fallback (skip broken rustore 417 and unreachable nashstore)
    for source in ("apkcombo", "fdroid"):
        for pkg in ([f"{app['package']}:{vcode}"] if vcode else []) + [app["package"]]:
            f = attempt(f"apkdgo/{source}/{pkg}", [dl_tools["apkd"], "-s", source, "-p", pkg, "-O", str(dl), "-F"], timeout=60)
            if f:
                return f, source

    raise SystemExit("all downloads failed:\n" + "\n".join(errors))


def ensure_apk(path, work, editor_jar):
    """Merge split bundles (.apkm/.xapk/apks) into one installable apk."""
    with zipfile.ZipFile(path) as z:
        apks = [n for n in z.namelist() if n.endswith(".apk")]
    if not apks:
        return path  # already a plain apk
    merged = str(Path(work) / "merged.apk")
    run(["java", "-jar", editor_jar, "m", "-i", path, "-o", merged])
    return merged


def badging(apk):
    aapt2 = sorted(glob.glob(os.path.expandvars("$ANDROID_HOME/build-tools/*/aapt2")))[-1]
    out = subprocess.check_output([aapt2, "dump", "badging", apk], text=True)
    m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'", out)
    return m.group(1), int(m.group(2)), m.group(3)


def sha256(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for c in iter(lambda: f.read(1 << 20), b""):
            h.update(c)
    return h.hexdigest()


def signing_cert_sha256():
    """Return lowercase hex SHA-256 of the release keystore certificate DER bytes."""
    der = subprocess.check_output([
        "keytool", "-exportcert",
        "-keystore", os.environ["KEYSTORE_PATH"],
        "-storepass", os.environ["KEYSTORE_PASSWORD"],
        "-alias", os.environ["KEY_ALIAS"],
    ])
    return hashlib.sha256(der).hexdigest()


def encrypt_asset(src_apk, dst_bin):
    """Stream-encrypt an APK with AES-256-CTR (MENC v2) keyed from the release signing cert SHA-256."""
    from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes

    cert_hex = signing_cert_sha256()
    key = hashlib.sha256(f"morphe-asset-v1:{cert_hex}".encode("utf-8")).digest()
    header = b"MENC\x02"
    iv = os.urandom(16)
    encryptor = Cipher(algorithms.AES(key), modes.CTR(iv)).encryptor()
    with open(src_apk, "rb") as fin, open(dst_bin, "wb") as fout:
        fout.write(header)
        fout.write(iv)
        while True:
            chunk = fin.read(1 << 20)
            if not chunk:
                break
            fout.write(encryptor.update(chunk))
        tail = encryptor.finalize()
        if tail:
            fout.write(tail)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--app", required=True)
    ap.add_argument("--config", default="config/apps.json")
    ap.add_argument("--prev", default="prev/versions.json")
    ap.add_argument("--out", required=True)
    ap.add_argument("--work", default="work")
    ap.add_argument("--cli", required=True)
    ap.add_argument("--editor", required=True)
    ap.add_argument("--lspatch", default="")
    ap.add_argument("--apkmd", required=True)
    ap.add_argument("--apkd", required=True)
    ap.add_argument("--apkeep", required=True)
    ap.add_argument("--apkmd-orig", default="")
    ap.add_argument("--apkmd-fork", default="")
    ap.add_argument("--force", action="store_true")
    ap.add_argument("--version", default="", help="pin stock app version")
    a = ap.parse_args()

    cfg = json.load(open(a.config))
    app = next(x for x in cfg["apps"] if x["id"] == a.app)
    out, work = Path(a.out), Path(a.work)
    out.mkdir(parents=True, exist_ok=True)
    work.mkdir(parents=True, exist_ok=True)

    def status(**kw):
        json.dump(kw, open(out / "status.json", "w"), indent=2)

    try:
        is_lspatch = app.get("patcher") == "lspatch"
        if is_lspatch:
            if not a.lspatch or not os.path.exists(a.lspatch):
                raise SystemExit("--lspatch jar is missing")
            lspatch_tag = gh_tag("JingMatrix/LSPatch")
            if app.get("module_file"):
                module_apk = app["module_file"]
                if not os.path.exists(module_apk):
                    raise SystemExit(f"module file not found: {module_apk}")
                _, _, mod_vname = badging(module_apk)
                tag = f"v{mod_vname.lstrip('v')}-{lspatch_tag}" if mod_vname else lspatch_tag
            elif app.get("module_repo") and app.get("module_asset"):
                mod_tag = gh_tag(app["module_repo"])
                module_apk = gh_download(app["module_repo"], app["module_asset"], work, mod_tag)
                tag = f"{mod_tag}-{lspatch_tag}"
            else:
                raise SystemExit("lspatch app requires module_file or module_repo+module_asset")
            patches_repo = app.get("module_repo") or "JingMatrix/LSPatch"
            cands = [(a.version, "")] if a.version else [("", "")]
        else:
            tag = gh_tag(app["bundle_repo"])
            bundle = gh_download(app["bundle_repo"], app["bundle_asset"], work, tag)
            patches_repo = app["bundle_repo"]
            if a.version:
                cands = [(a.version, "")]
            elif app.get("latest"):
                cands = [("", "")]
            else:
                cands = supported_versions(a.cli, bundle, app["package"])[:6]

        prev = {}
        if os.path.exists(a.prev):
            prev = next((x for x in json.load(open(a.prev)).get("apps", []) if x["id"] == app["id"]), {})
        prev_asset_ok = bool(prev.get("asset")) and (Path(a.prev).parent / prev["asset"]).exists()
        prev_encrypt_ok = bool(prev.get("encrypted")) == bool(app.get("encrypt")) and (
            not app.get("encrypt") or prev.get("encVersion") == 2
        )
        newest = cands[0][0]
        if not is_lspatch and not app.get("latest") and not a.force and prev_asset_ok and prev_encrypt_ok and prev.get("patchesVersion") == tag and (app.get("any_version") or prev.get("appVersion") == newest):
            status(status="skipped", reason="no change", patchesVersion=tag, appVersion=newest)
            return
        if not is_lspatch and not app.get("latest") and not a.force and prev_asset_ok and prev_encrypt_ok and prev.get("patchesVersion") == tag and prev.get("appVersion"):
            # same patches: only look at builds newer than what we already ship (never downgrade)
            cands = [c for c in cands if vkey(c[0]) > vkey(prev["appVersion"])] or cands[:1]

        tools = {"apkeep": a.apkeep, "apkd": a.apkd, "apkmirror": a.apkmd, "apkmirror_orig": a.apkmd_orig, "apkmirror_fork": a.apkmd_fork}
        stock = provider = used_version = used_vcode = None
        for version, vcode in cands:
            print(f"::group::try {app['id']} {version}", flush=True)
            try:
                stock, provider = download_stock(app, version, vcode, work, tools)
                used_version, used_vcode = version, vcode
                print("::endgroup::")
                break
            except SystemExit as e:
                print(f"no source has {version}: {str(e)[:300]}")
                print("::endgroup::")
        if not stock:
            raise SystemExit("no source could provide any of: " + ", ".join(v for v, _ in cands))
        version, vcode = used_version, used_vcode

        def validate_stock(raw_path):
            merged = ensure_apk(raw_path, work, a.editor)
            with zipfile.ZipFile(merged) as z:
                abis = {n.split("/")[1] for n in z.namelist() if n.startswith("lib/") and n.count("/") >= 2}
            if abis and "arm64-v8a" not in abis and not app.get("allow_32bit"):
                raise ValueError(f"base APK has no arm64-v8a libs (only {sorted(abis)}): wrong ABI variant")
            _, sc, sn = badging(merged)
            bad = (sc != int(vcode)) if vcode else (sn != version)
            if bad and not app.get("any_version"):
                raise ValueError(f"downloaded base APK is {sn} ({sc}), not the wanted {version}")
            return merged

        try:
            stock = validate_stock(stock)
        except Exception as e:
            _purge_stock_cache(app["id"])
            if provider == "cache":
                print(f"::warning::cached stock APK failed validation ({e}); purged cache and re-downloading", flush=True)
                stock, provider = _download_stock(app, version, vcode, work, tools)
                STOCK_CACHE.mkdir(parents=True, exist_ok=True)
                ext = os.path.splitext(stock)[1] or ".apk"
                shutil.copy(stock, STOCK_CACHE / f"{app['id']}-{version}{ext}")
                Path("stock-cache.changed").write_text("1")
                stock = validate_stock(stock)
            else:
                raise SystemExit(str(e))

        if (is_lspatch or app.get("latest")) and not a.force:
            _, _, sn = badging(stock)
            if prev_asset_ok and prev_encrypt_ok and prev.get("patchesVersion") == tag and prev.get("appVersion") == sn:
                status(status="skipped", reason="no change", patchesVersion=tag, appVersion=sn)
                return

        if is_lspatch:
            lspatch_out = work / "lspatch-out"
            _fresh(lspatch_out)
            run(build_lspatch_cmd(a.lspatch, stock, module_apk, lspatch_out, app.get("sigbypass_lv", 0)))
            apks = sorted(glob.glob(str(lspatch_out / "*.apk")))
            if not apks:
                raise SystemExit("lspatch produced no output APK")
            patched = apks[0]
        else:
            patched = str(work / "patched.apk")
            # default patch set, plus any patches the app config forces on (e.g. GmsCore support)
            selection_args = build_patch_selection_args(app)
            pcmd = ["java", "-jar", a.cli, "patch", "-p", bundle, *selection_args,
                    *(["--exclusive"] if app.get("exclusive") else []),
                    "-o", patched,
                    "--keystore", os.environ["KEYSTORE_PATH"],
                    "--keystore-password", os.environ["KEYSTORE_PASSWORD"],
                    "--keystore-entry-alias", os.environ["KEY_ALIAS"],
                    "--keystore-entry-password", os.environ["KEY_PASSWORD"],
                    "--striplibs", "arm64-v8a,armeabi-v7a" if app.get("allow_32bit") else "arm64-v8a",   # arm64 only (allow_32bit apps keep v7a too)
                    "--continue-on-error",
                    stock]
            print("+", " ".join(map(str, pcmd)), flush=True)
            proc = subprocess.Popen(pcmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
            applied0 = False
            for line in proc.stdout:
                print(line, end="", flush=True)
                if "Applying 0 patches" in line:
                    applied0 = True
            if proc.wait() != 0:
                raise subprocess.CalledProcessError(proc.returncode, pcmd)
            if applied0:   # e.g. the app version is not one the patches support: never ship an unpatched build
                raise SystemExit("0 patches applied: this app version is not supported by the patch bundle")

        pkg, vcode, vname = badging(patched)
        real = vname or version
        encrypted = bool(app.get("encrypt"))
        plain_sha256 = sha256(patched)
        if encrypted:
            asset = f"{app['id']}-{real}-patches-{tag.lstrip('v')}.bin"
            final = out / asset
            encrypt_asset(patched, final)
            os.remove(patched)
        else:
            asset = f"{app['id']}-{real}-patches-{tag.lstrip('v')}.apk"
            final = out / asset
            os.replace(patched, final)
        meta = {
            "id": app["id"], "name": app["name"], "package": pkg,
            "appVersion": real, "appVersionCode": vcode,
            "patchesRepo": patches_repo, "patchesVersion": tag,
            "asset": asset, "sha256": plain_sha256, "size": final.stat().st_size,
            "source": provider,
            **({"encrypted": True, "encVersion": 2} if encrypted else {}),
        }
        json.dump(meta, open(out / "meta.json", "w"), indent=2)
        status(status="built", **{k: meta[k] for k in ("appVersion", "patchesVersion")})
    except BaseException as e:  # keep matrix going; release job carries over previous build
        status(status="failed", error=str(e))
        print("::error::" + str(e))
        sys.exit(0)


if __name__ == "__main__":
    main()

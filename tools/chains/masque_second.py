"""Trames CI: WARP MASQUE as layer 2 on real WARP, configs from the app's code:
  curl -> Xray MASQUE client -> layer 1 (VLESS+TLS in Xray, or the official
  Hysteria 2 client) -> its server on this machine -> Cloudflare
usage: masque_second.py <xray> <hysteria> <driver.jar> <profile.json>"""
import json, os, subprocess, sys, tempfile, time

X, H, JAR, PROFILE = [os.path.abspath(a) for a in sys.argv[1:5]]
HERE = os.path.dirname(os.path.abspath(__file__))
W = tempfile.mkdtemp(); os.chdir(W)
U, L1, OUT = "11111111-2222-4333-8444-555555555555", 11480, 11400
sh = lambda c: subprocess.check_output(c, shell=True, text=True)
sh("openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 2 -subj /CN=hy.test "
   "-addext subjectAltName=DNS:hy.test -keyout k.pem -out c.pem 2>/dev/null")
PIN = sh("openssl x509 -in c.pem -noout -fingerprint -sha256").strip().split("=")[1].replace(":", "").lower()
java = lambda *a: subprocess.run(["java", "-cp", JAR, "LiveTestKt", *a], check=True, capture_output=True, text=True).stdout
def bg(cmd, log): return subprocess.Popen(cmd, stdout=open(log, "a"), stderr=subprocess.STDOUT)
def curl(url, t, *x):
    r = subprocess.run(["curl", "-sS", "--max-time", str(t), "--socks5-hostname", f"u:p@127.0.0.1:{OUT}", *x, url], capture_output=True, text=True)
    return r.returncode, r.stdout
def warp(t=6):
    c, o = curl("https://www.cloudflare.com/cdn-cgi/trace", t); return c == 0 and "warp=on" in o
def wait(limit):
    t0 = time.time()
    while time.time() - t0 < limit:
        if warp(): return round(time.time() - t0, 1)
        time.sleep(0.5)

json.dump({"log": {"loglevel": "warning", "access": W + "/vless-access.log"}, "inbounds": [{"listen": "127.0.0.1", "port": 20443, "protocol": "vless",
    "settings": {"clients": [{"id": U}], "decryption": "none"}, "streamSettings": {"network": "tcp", "security": "tls",
    "tlsSettings": {"certificates": [{"certificateFile": W + "/c.pem", "keyFile": W + "/k.pem"}]}}}], "outbounds": [{"protocol": "freedom"}]}, open("vless.json", "w"))
open("hy.yaml", "w").write(f"listen: 127.0.0.1:20444\ntls: {{cert: {W}/c.pem, key: {W}/k.pem}}\nauth: {{type: password, password: pw}}\n")
open("l1-vless.json", "w").write(java("xray", f"vless://{U}@127.0.0.1:20443?encryption=none&security=tls&sni=hy.test&pcs={PIN}&type=tcp#l1", str(L1)))
json.dump({"server": "127.0.0.1:20444", "auth": "pw", "tls": {"sni": "hy.test", "insecure": True, "pinSHA256": PIN},
           "socks5": {"listen": f"127.0.0.1:{L1}", "username": "u", "password": "p"}}, open("l1-hy.json", "w"))
LAYERS = {
    "VLESS": ([X, "run", "-c", "vless.json"], [X, "run", "-c", "l1-vless.json"]),
    "Hysteria 2": ([H, "server", "-c", "hy.yaml", "--disable-update-check"], [H, "client", "-c", "l1-hy.json", "--disable-update-check"]),
}
fails = 0
for name, (srv, cli) in LAYERS.items():
    for tr in ("h3", "h2"):
        time.sleep(4); logs = [f"{name[0]}{tr}-{x}.log" for x in ("server", "l1", "masque")]
        s = bg(srv, logs[0]); time.sleep(1); c = bg(cli, logs[1]); time.sleep(1)
        open("m.json", "w").write(java("xraymasque", PROFILE, tr, str(OUT), str(L1)))
        m = bg([X, "run", "-c", "m.json"], logs[2])
        first = wait(30); res = {"first": first}
        if first is not None:
            u = subprocess.run([sys.executable, HERE + "/../usque/udp_check.py", str(OUT), "u", "p"], capture_output=True, text=True)
            res["udp"] = u.returncode == 0
            rc, o = curl("https://speed.cloudflare.com/__down?bytes=50000000", 60, "-o", "/dev/null", "-w", "%{http_code} %{size_download} %{speed_download}")
            code, size, v = o.split(); res["50 MB"] = f"{float(v)*8/1e6:.0f} Mbit/s" if size == "50000000" else f"FAIL curl {rc} HTTP {code} {size} B"
            time.sleep(75); res["after 75 s idle"] = wait(30)
            s.terminate(); s.wait(); time.sleep(3); s = bg(srv, logs[0]); res["server restart"] = wait(120)
            c.terminate(); c.wait(); time.sleep(3); c = bg(cli, logs[1]); res["layer 1 restart"] = wait(120)
        # speed.cloudflare.com may answer 429/5xx by itself: reported, not counted
        ok = first is not None and res["udp"] and None not in res.values()
        if name == "VLESS" and first is not None and f"{'udp' if tr == 'h3' else 'tcp'}:162.159.198." not in open("vless-access.log").read():
            ok = False; res["through layer 1"] = False
        fails += not ok
        print(f"{'OK  ' if ok else 'FAIL'} {name} -> MASQUE {tr}: " + ", ".join(f"{k}={v}" for k, v in res.items()), flush=True)
        if not ok:
            for l in logs[1:]: print("    " + l + "\n      " + "\n      ".join(open(l).read().splitlines()[-10:]), flush=True)
        for p in (m, c, s): p.terminate(); p.wait()
        open("vless-access.log", "w").close()
sys.exit(1 if fails else 0)

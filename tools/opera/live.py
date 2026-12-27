#!/usr/bin/env python3
"""Trames CI: Opera Proxy end to end, with the app's arguments and configs.

live.py <opera> <xray> <test.jar>
"""
import base64, json, os, socket, struct, subprocess, sys, time

OPERA, XRAY, JAR = sys.argv[1:4]
fails = 0


def kt(*a):
    return subprocess.run(["java", "-cp", JAR, "OperaTestKt", *map(str, a)], check=True, capture_output=True, text=True).stdout


def ok(name, good, note=""):
    global fails
    fails += not good
    print(("OK   " if good else "FAIL ") + name, note, flush=True)


def curl(*a):
    r = subprocess.run(["curl", "-sS", "-m", "30", *a], capture_output=True, text=True)
    return r.stdout.strip() + (" | " + r.stderr.strip() if r.stderr else "")


def wait_line(path, text, proc, secs):
    end = time.time() + secs
    while time.time() < end:
        if text in open(path).read():
            return True
        if proc.poll() is not None:
            return False
        time.sleep(0.2)
    return False


def dns_over_socks(port, name):
    """A UDP DNS question through the SOCKS5, as hev-socks5-tunnel sends it."""
    s = socket.create_connection(("127.0.0.1", port), 5)
    s.settimeout(20)
    s.sendall(b"\x05\x01\x02"); s.recv(2)
    s.sendall(b"\x01\x01u\x01p"); s.recv(2)
    s.sendall(b"\x05\x03\x00\x01" + b"\0" * 6)
    r = s.recv(64)
    relay = struct.unpack(">H", r[-2:])[0]
    u = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    u.settimeout(20)
    q = b"\x12\x34\x01\x00\x00\x01" + b"\0" * 6 + b"".join(bytes([len(p)]) + p.encode() for p in name.split(".")) + b"\0\0\x01\0\x01"
    u.sendto(b"\0\0\0\x01" + socket.inet_aton("1.1.1.1") + b"\0\x35" + q, ("127.0.0.1", relay))
    a = u.recvfrom(2048)[0][10:]
    return struct.unpack(">H", a[6:8])[0]


def run(name, sni, base, upstream=None, full=False):
    op, sp = base, base + 1
    env = dict(os.environ, TRAMES_PROXY_AUTH="lu:lp")
    args = kt("args", op, sni, *([upstream] if upstream else [])).split("\n")[:-1]
    log = f"/tmp/opera-{base}.log"
    t = time.time()
    o = subprocess.Popen([OPERA, *args], env=env, stdout=open(log, "w"), stderr=subprocess.STDOUT)
    x = None
    try:
        up = wait_line(log, "READY opera-proxy", o, 60)
        ok(f"{name}: opera-proxy ready", up, f"{time.time() - t:.1f} s")
        if not up:
            print(open(log).read()[-3000:])
            return
        conf = f"/tmp/opera-{base}.json"
        open(conf, "w").write(kt("xray", op, "lu", "lp", sp))
        x = subprocess.Popen([XRAY, "run", "-c", conf], stdout=open(f"/tmp/xray-{base}.log", "w"), stderr=subprocess.STDOUT)
        time.sleep(2)
        px = ["--socks5-hostname", f"u:p@127.0.0.1:{sp}"]
        code = curl(*px, "-o", "/dev/null", "-w", "%{http_code}", "http://cp.cloudflare.com/generate_204")
        a = kt("check", sp).strip()
        ok(f"{name}: the app's traffic check", a.startswith("ok"), f"{a}, HTTP {code}")
        trace = dict(l.split("=", 1) for l in curl(*px, "https://www.cloudflare.com/cdn-cgi/trace").splitlines() if "=" in l)
        ok(f"{name}: HTTPS", "ip" in trace, f"exit {trace.get('loc')} {trace.get('colo')}")
        if not full:
            return
        mine = curl("-w", "", "https://www.cloudflare.com/cdn-cgi/trace")
        ok("exit address differs from the runner's", f"ip={trace.get('ip')}" not in mine.splitlines())
        code = curl("-o", "/dev/null", "-w", "%{http_connect}", "-x", f"http://127.0.0.1:{op}", "https://www.cloudflare.com/")
        ok("local proxy refuses other apps", code.startswith("407"), code[:60])
        try:
            n = dns_over_socks(sp, "example.com")
        except Exception as e:
            n = repr(e)
        ok("DNS over UDP is answered inside the tunnel", isinstance(n, int) and n > 0, f"{n} answers")
        speed = curl(*px, "-o", "/dev/null", "-w", "%{http_code} %{size_download} %{speed_download}", "-L",
                     # not Cloudflare: it refuses some of Opera's exit addresses
                     "https://github.com/XTLS/Xray-core/releases/download/v26.12.22/Xray-linux-64.zip")
        ok("17 MB download", speed.startswith("200 17"), speed)
        for host in ("api.devices.cloudflare.com", "api.cloudflareclient.com"):
            # a new key each time: Cloudflare refuses one it already knows
            key = base64.b64encode(os.urandom(32)).decode()
            tos = time.strftime("%Y-%m-%dT%H:%M:%S.000Z", time.gmtime())
            body = json.dumps({"fcm_token": "", "install_id": "", "key": key, "locale": "en_US", "model": "Pixel", "tos": tos,
                               "serial_number": "", "os_version": "16", "key_type": "curve25519", "tunnel_type": "wireguard"})
            a = curl(*px, "-H", "CF-Client-Version: a-6.38.9-5641", "-H", "User-Agent: 1.1.1.1/6.38.9-5641 (Android 16.0.0)",
                     "-H", "Content-Type: application/json; charset=UTF-8", "-d", body, f"https://{host}/v0a5641/reg")
            try:
                good = bool(json.loads(a)["id"] and json.loads(a)["token"])
            except Exception:
                good = False
            ok(f"WARP registration through Opera, {host}", good, "" if good else a[:200])
    finally:
        for p in (x, o):
            if p:
                p.terminate()
                p.wait(10)


run("no SNI", "", 21000, full=True)
run("SNI yandex.ru", "yandex.ru", 21050)
run("SNI ozon.ru", "ozon.ru", 21010)
run("SNI wb.ru", "wb.ru", 21020)
open("/tmp/up.json", "w").write(kt("socks", 21099))
u = subprocess.Popen([XRAY, "run", "-c", "/tmp/up.json"], stdout=open("/tmp/up.log", "w"), stderr=subprocess.STDOUT)
time.sleep(1)
run("behind another layer", "", 21030, upstream=21099)
seen = open("/tmp/up.log").read()
ok("the layer carries Opera's API and the proxy connection", "api2.sec-tunnel.com" in seen and seen.count("accepted") >= 2)
u.terminate()
# A blocked address: the attempt must give up quickly
t = time.time()
r = subprocess.run([OPERA, *kt("blocked", 21040).split("\n")[:-1]], capture_output=True, text=True, timeout=60)
ok("blocked API: gives up within one step", r.returncode != 0 and time.time() - t < 10, f"{time.time() - t:.1f} s")
# Servers that never answer, after a registration that worked: the app's message
a = kt("args", 21060, "yandex.ru").split("\n")[:-1]
r = subprocess.run([OPERA, *a, "-server-selection-timeout", "1ms"], capture_output=True, text=True, timeout=60)
kind = subprocess.run(["java", "-cp", JAR, "OperaTestKt", "failure"], input=r.stdout + r.stderr, capture_output=True, text=True).stdout.strip()
ok("silent servers are recognised", kind == "NO_SERVER", kind)
print(subprocess.run([OPERA, "-list-countries", "-verbosity", "40"], capture_output=True, text=True, timeout=60).stdout)
sys.exit(1 if fails else 0)

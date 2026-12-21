#!/usr/bin/env bash
# Trames CI: a Hysteria 2 layer behind a previous layer, built with the app's
# own code (XrayConfig.udpRelay + HysteriaConfig, as CoreProcess does):
#   curl -> official Hysteria 2 client -> Xray UDP relay -> previous layer's
#   SOCKS5 (here a local Xray with UDP) -> official Hysteria 2 server.
# usage: chain_test.sh <xray> <hysteria> <driver.jar>
set -u
X=$1; H=$2; JAR=$3
W=/tmp/hy2chain; rm -rf $W; mkdir -p $W; cd $W
fails=0

openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 2 \
  -subj /CN=hy.test -addext subjectAltName=DNS:hy.test -keyout k.pem -out c.pem 2>/dev/null
PIN=$(openssl x509 -in c.pem -noout -fingerprint -sha256 | cut -d= -f2)

# sniGuard off: the IP case sends no SNI (Go never puts an IP there)
cat > server.yaml <<Y
listen: 127.0.0.1:19443
tls: {cert: $W/c.pem, key: $W/k.pem, sniGuard: disable}
auth: {type: password, password: pw}
obfs: {type: salamander, salamander: {password: obfspw}}
Y
server() { "$H" server -c server.yaml --disable-update-check > server.log 2>&1 & SERVER=$!; sleep 1; }
server

cat > upstream.json <<J
{"log":{"loglevel":"warning","access":"$W/up-access.log"},
 "inbounds":[{"listen":"127.0.0.1","port":11180,"protocol":"socks","settings":{"auth":"password","accounts":[{"user":"u","pass":"p"}],"udp":true}}],
 "outbounds":[{"protocol":"freedom"}]}
J
"$X" run -c upstream.json > upstream.log 2>&1 & UP=$!

trace() { curl -fsS --max-time "${2:-15}" --socks5-hostname u:p@127.0.0.1:11181 https://www.cloudflare.com/cdn-cgi/trace 2>/dev/null; }

run_case() { # name link
  local name=$1 link=$2
  java -cp "$JAR" LiveTestKt hy2chain "$link" 127.0.0.1 11181 17443 11180 u p $W || { echo "FAIL $name: config"; fails=$((fails+1)); return; }
  "$X" run -c relay.json > relay.log 2>&1 & RELAY=$!
  "$H" client -c hysteria.json --disable-update-check > client.log 2>&1 & CLIENT=$!
  local ok=0
  for i in $(seq 1 20); do trace 5 > /dev/null && { ok=1; break; }; sleep 0.5; done
  if [ $ok = 1 ] && grep -q "udp:127.0.0.1:19443" up-access.log; then
    echo "OK   $name: $(trace | grep -E '^(ip|warp)=' | tr '\n' ' ')(QUIC went through the previous layer)"
  else
    echo "FAIL $name"; tail -n 5 client.log relay.log | sed 's/^/    /'; fails=$((fails+1))
  fi
}
stop_case() { kill $CLIENT $RELAY 2>/dev/null; wait $CLIENT $RELAY 2>/dev/null; : > up-access.log; }

run_case "pinSHA256 + Salamander" "hysteria2://pw@hy.test:19443/?sni=hy.test&insecure=1&pinSHA256=$PIN&obfs=salamander&obfs-password=obfspw#pin"
echo "--- server restart, the client must reconnect by itself"
kill $SERVER; wait $SERVER 2>/dev/null; sleep 2; server
t0=$(date +%s); back=0
for i in $(seq 1 30); do trace 5 > /dev/null && { back=1; break; }; sleep 2; done
if [ $back = 1 ]; then echo "OK   reconnected after $(( $(date +%s) - t0 )) s"; else echo "FAIL no reconnect"; tail -n 5 client.log; fails=$((fails+1)); fi
echo "--- previous layer restart"
kill $UP; wait $UP 2>/dev/null; sleep 1; "$X" run -c upstream.json > upstream.log 2>&1 & UP=$!
t0=$(date +%s); back=0
for i in $(seq 1 30); do trace 5 > /dev/null && { back=1; break; }; sleep 2; done
if [ $back = 1 ]; then echo "OK   reconnected after $(( $(date +%s) - t0 )) s"; else echo "FAIL no reconnect"; tail -n 5 client.log; fails=$((fails+1)); fi
stop_case

run_case "insecure=1, IP address, no SNI" "hysteria2://pw@127.0.0.1:19443/?insecure=1&obfs=salamander&obfs-password=obfspw#insecure"
stop_case
run_case "port range in the link (first port used)" "hysteria2://pw@hy.test:19443,20000-20010/?sni=hy.test&insecure=1&pinSHA256=$PIN&obfs=salamander&obfs-password=obfspw#hop"
stop_case

kill $SERVER $UP 2>/dev/null
[ $fails -eq 0 ] || { echo "$fails case(s) failed"; exit 1; }

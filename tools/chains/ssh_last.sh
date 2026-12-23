#!/usr/bin/env bash
# Trames CI: a chain with SSH as the last layer (see SshChainTest.kt).
# usage: ssh_last.sh <xray> <kotlinc> [compile only: 1]
set -euo pipefail
X=$1; K=$2; T="$(cd "$(dirname "$0")" && pwd)"; S="$T/../../app/src/main/java/app/slipnet"
W=$(mktemp -d)
M=https://repo1.maven.org/maven2
get() { curl -fsSL --retry 3 -o "$W/$(basename "$1")" "$M/$1"; }
get com/github/mwiede/jsch/2.27.7/jsch-2.27.7.jar
get org/bouncycastle/bcprov-jdk18on/1.80/bcprov-jdk18on-1.80.jar
get org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.8.1/kotlinx-coroutines-core-jvm-1.8.1.jar
CP=$(ls "$W"/*.jar | paste -sd:)
# two enums out of files that need the whole app
{ echo 'package app.slipnet.domain.model'; sed -n '/^enum class SshAuthType/,/^}/p' "$S/domain/model/ServerProfile.kt"; } > "$W/A.kt"
{ echo 'package app.slipnet.data.local.datastore'; sed -n '/^enum class DomainRoutingMode/,/^}/p' "$S/data/local/datastore/PreferencesDataStore.kt"; } > "$W/B.kt"
"$K" -nowarn -d "$W/t.jar" -include-runtime -cp "$CP" "$W/A.kt" "$W/B.kt" "$T"/AndroidStubs.kt "$T"/AndroidContextStub.kt "$T"/SshChainTest.kt \
  "$S"/tunnel/{SshTunnelInstance,PayloadSocketFactory,TlsSocketFactory,ProxyHttpConnect,ProxyWebSocket,ProtocolSniffer,NaiveSocksProxy,LocalProxyAuth,DomainRouter,DnsUtils,RateLimiter}.kt "$S"/util/AppLog.kt \
  "$S"/trames/core/{SocksCheck,FwdUdpCheck,ShareLinks,MiniJson,XDrive,CoreConfigs,MasqueConf}.kt
[ -z "${3:-}" ] || { echo compiled; exit 0; }
ssh-keygen -q -t ed25519 -N '' -f "$W/host"; ssh-keygen -q -t ed25519 -N '' -f "$W/id"
cp "$W/id.pub" "$W/auth"; chmod 700 "$W"; chmod 600 "$W/auth"
cat > "$W/sshd.conf" <<C
Port 23022
ListenAddress 127.0.0.1
HostKey $W/host
AuthorizedKeysFile $W/auth
PidFile $W/pid
StrictModes no
UsePAM no
PasswordAuthentication no
AllowTcpForwarding yes
C
/usr/sbin/sshd -D -e -f "$W/sshd.conf" > "$W/sshd.log" 2>&1 & P1=$!
cat > "$W/up.json" <<J
{"log":{"loglevel":"warning","access":"$W/access.log"},"inbounds":[{"listen":"127.0.0.1","port":23079,"protocol":"socks","settings":{"udp":true}}],
 "outbounds":[{"protocol":"freedom","settings":{"finalRules":[{"action":"allow","ip":["127.0.0.0/8"]}]}}]}
J
"$X" run -c "$W/up.json" > "$W/up.log" 2>&1 & P2=$!
trap 'kill $P1 $P2 2>/dev/null || true' EXIT
sleep 2
java -cp "$W/t.jar:$CP" SshChainTestKt 23079 23022 "$(whoami)" "$W/id" 2> "$W/app.log" || { tail -n 25 "$W/app.log" "$W/sshd.log"; exit 1; }
grep -q 'tcp:127.0.0.1:23022' "$W/access.log" && echo "OK   the SSH connection went through the previous layer"

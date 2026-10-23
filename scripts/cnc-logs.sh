#!/bin/sh
# Read-only health check of custom DPM packages on a CNC cluster. Changes nothing.
#
# Usage: scripts/cnc-logs.sh <cnc-host> [ssh-user] [KPI-name]
#   KPI-name is the policy "name", for example IOSXR8kNPUResources (optional).
#   Set SSH="sshpass -e ssh" (with SSHPASS exported) to avoid the password prompt.
set -eu

HOST=${1:?usage: $0 <cnc-host> [ssh-user] [KPI-name]}
USER_NAME=${2:-cw-admin}
KPI=${3:-}
SSH=${SSH:-ssh}

# shellcheck disable=SC2029
$SSH -o StrictHostKeyChecking=accept-new "$USER_NAME@$HOST" "KPI='$KPI' sh -s" <<'REMOTE' 2>&1 | grep -v pkg_resources
K="sudo kubectl --kubeconfig /etc/kubernetes/admin.conf -n default"
PODS=$($K get pods -o name | grep cw-performance-service | sed 's#pod/##')
section() { printf '\n===== %s\n' "$1"; }

section "Pods"
$K get pods | grep -E 'NAME|cw-performance-service|cli-collector|gnmi-collector|snmp-collector'

for P in $PODS; do
  X="$K exec $P --"
  section "$P: packages loaded (/tmp/custom-packages.csv: zip,timestamp,md5)"
  $X cat /tmp/custom-packages.csv 2>/dev/null || echo "(none)"
  section "$P: installed parser jars, policies, profiles"
  $X sh -c 'ls /opt/robot/bin/jars | grep "^pm_"; ls /opt/robot/custompolicy /opt/robot/customprofile' 2>/dev/null
  section "$P: package loader output (cw-performance-service_stdout.log)"
  $X sh -c 'grep -E "Preparing third party|Sorting PM packages|Latest version|jar is safe|is not safe|WARN|ERROR" /var/log/robot/cw-performance-service_stdout.log | tail -15'
  section "$P: code checker (/var/log/robot/code-checker.log)"
  $X sh -c 'tail -6 /var/log/robot/code-checker.log'
  section "$P: profile/package consistency (debug API dps/verify, dps/status)"
  $X curl -s localhost:8080/crosswork/performance/v1/debug/dps/verify; echo
  $X curl -s localhost:8080/crosswork/performance/v1/debug/dps/status | head -c 2000; echo
  if [ -n "$KPI" ]; then
    section "$P: policy scheduling for $KPI (performance-collectors.log)"
    $X sh -c "grep -E \"PM Schema=$KPI\\]|_${KPI}_\" /var/log/robot/performance-collectors.log | tail -10"
    section "$P: errors for $KPI (performance-collectors.log, performance-service_stdout.log)"
    $X sh -c "grep -hE \"ERROR|Exception\" /var/log/robot/performance-collectors.log /var/log/robot/performance-service_stdout.log | grep -F \"$KPI\" | tail -10"
  fi
done
REMOTE

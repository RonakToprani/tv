#!/usr/bin/env sh
# Fetches the upstream game repositories into server/src/ (shallow clones).
# Re-run to add missing ones; use `--update` to pull the latest commit of each.
set -eu
cd "$(dirname "$0")"
mkdir -p src
REPOS="
Hartwich/Open-Party-Lab
leadupofficial/playwithtv
tim4724/HexStacker-Party
haranishi/irori
Pandaqi/pizza-peers
jbowens/codenames
qwendor/pocketsports
SST47/swing-sports
doncebay/tennis-training
IACBI/matah
bearni95/rumpus
"
for r in $REPOS; do
  name=$(basename "$r")
  if [ -d "src/$name/.git" ]; then
    if [ "${1:-}" = "--update" ]; then
      echo "updating $name"; git -C "src/$name" pull -q --ff-only
    else
      echo "have     $name"
    fi
  else
    echo "cloning  $name"; git clone -q --depth 1 "https://github.com/$r.git" "src/$name"
  fi
done
echo "done. Next: cp .env.example .env (edit it), then: docker compose up -d --build"

#!/bin/bash
# SSH forced command for the CI deploy key (authorized_keys command="..."). The key can do exactly one thing:
# deploy an image tag to an environment. Anything else is refused, so a leaked CI key can't get a shell.
#   ssh deploy@vm "deploy staging sha-1a2b3c4"
set -euo pipefail
read -r -a args <<< "${SSH_ORIGINAL_COMMAND:-}"
if [[ ${#args[@]} -eq 3 && "${args[0]}" == "deploy" && "${args[1]}" =~ ^(staging|prod)$ && "${args[2]}" =~ ^sha-[0-9a-f]{7,40}$ ]]; then
  exec "$(dirname "$0")/deploy.sh" "${args[1]}" "${args[2]}"
fi
echo "refused: only 'deploy staging|prod sha-<commit>' is allowed" >&2
exit 1

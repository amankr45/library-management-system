#!/usr/bin/env bash
set -euo pipefail

# Idempotent GitHub Rulesets apply and drift-audit script.
#
# Usage:
#   .github/scripts/sync-rulesets.sh --check [--repo OWNER/REPO] [--dir PATH]
#   .github/scripts/sync-rulesets.sh --apply [--repo OWNER/REPO] [--dir PATH]
#   .github/scripts/sync-rulesets.sh --validate-local [--dir PATH]

MODE=""
REPO=""
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
RULESETS_DIR="${REPO_ROOT}/.github/rulesets"
API_HEADERS=(
  -H "Accept: application/vnd.github+json"
  -H "X-GitHub-Api-Version: 2022-11-28"
)

usage() {
  cat <<'EOF'
Usage: sync-rulesets.sh <mode> [options]

Modes (choose one):
  --check           Audit live GitHub Rulesets against committed JSON manifests (exit 1 on drift).
  --apply           Idempotently create or update GitHub Rulesets from committed JSON manifests.
  --validate-local  Validate local JSON manifests offline without calling the GitHub API.

Options:
  --repo OWNER/REPO Target GitHub repository (default: inferred from git origin or gh).
  --dir PATH        Directory containing ruleset JSON manifests (default: .github/rulesets).
  -h, --help        Show this help message.

Requirements:
  - jq (all modes)
  - gh CLI authenticated with repository Administration permissions (--check and --apply)
EOF
}

die() {
  echo "ERROR: $*" >&2
  exit 1
}

require_cmd() {
  command -v "$1" >/dev/null 2>&1 || die "Required command '$1' is not installed or not in PATH."
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --check)
      [[ -z "$MODE" ]] || die "Specify only one mode (--check, --apply, or --validate-local)."
      MODE="check"
      shift
      ;;
    --apply)
      [[ -z "$MODE" ]] || die "Specify only one mode (--check, --apply, or --validate-local)."
      MODE="apply"
      shift
      ;;
    --validate-local)
      [[ -z "$MODE" ]] || die "Specify only one mode (--check, --apply, or --validate-local)."
      MODE="validate-local"
      shift
      ;;
    --repo)
      [[ $# -ge 2 ]] || die "--repo requires an OWNER/REPO argument."
      REPO="$2"
      shift 2
      ;;
    --dir)
      [[ $# -ge 2 ]] || die "--dir requires a directory path argument."
      RULESETS_DIR="$2"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      die "Unknown argument: $1 (use --help for usage)."
      ;;
  esac
done

[[ -n "$MODE" ]] || { usage >&2; exit 2; }

require_cmd jq

[[ -d "$RULESETS_DIR" ]] || die "Rulesets directory not found: $RULESETS_DIR"

mapfile -t MANIFESTS < <(find "$RULESETS_DIR" -maxdepth 1 -type f -name '*.json' | sort)
[[ "${#MANIFESTS[@]}" -gt 0 ]] || die "No *.json ruleset manifests found in $RULESETS_DIR"

validate_manifest() {
  local file="$1"
  jq -e '
    type == "object" and
    (.name | type == "string" and length > 0) and
    (.target == "branch" or .target == "tag") and
    (.enforcement == "active" or .enforcement == "disabled" or .enforcement == "evaluate") and
    ((.bypass_actors // []) | type == "array") and
    (.conditions | type == "object") and
    (.conditions.ref_name | type == "object") and
    (.conditions.ref_name.include | type == "array" and length > 0) and
    ((.conditions.ref_name.exclude // []) | type == "array") and
    (.rules | type == "array" and length > 0) and
    all(.rules[]; (.type | type == "string" and length > 0))
  ' "$file" >/dev/null || die "Invalid ruleset manifest schema in $file"
}

validate_all_manifests() {
  local -A seen_names=()
  local file name
  for file in "${MANIFESTS[@]}"; do
    validate_manifest "$file"
    name="$(jq -r '.name' "$file")"
    if [[ -n "${seen_names[$name]+x}" ]]; then
      die "Duplicate ruleset name '$name' found in $file and ${seen_names[$name]}"
    fi
    seen_names["$name"]="$file"
  done
}

validate_all_manifests

if [[ "$MODE" == "validate-local" ]]; then
  for file in "${MANIFESTS[@]}"; do
    name="$(jq -r '.name' "$file")"
    target="$(jq -r '.target' "$file")"
    enforcement="$(jq -r '.enforcement' "$file")"
    echo "OK: $(basename "$file") (name='${name}', target='${target}', enforcement='${enforcement}')"
  done
  exit 0
fi

require_cmd gh

detect_repo() {
  local url=""
  if git -C "$REPO_ROOT" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    url="$(git -C "$REPO_ROOT" remote get-url origin 2>/dev/null || true)"
  fi

  if [[ -n "$url" ]]; then
    # Match HTTPS (with optional credentials) or SSH GitHub remote URLs.
    if [[ "$url" =~ github\.com[:/]([^/]+/[^/.]+)(\.git)?$ ]]; then
      echo "${BASH_REMATCH[1]}"
      return 0
    fi
  fi

  gh repo view --json nameWithOwner -q .nameWithOwner 2>/dev/null || true
}

if [[ -z "$REPO" ]]; then
  REPO="$(detect_repo)"
fi
[[ -n "$REPO" ]] || die "Unable to determine GitHub repository. Pass --repo OWNER/REPO."

normalize_desired() {
  local file="$1"
  jq -S '
    def norm_rule:
      if .parameters? then
        .parameters |= (
          if .required_status_checks? then
            .required_status_checks |= (
              map({context, integration_id})
              | sort_by(.context, (.integration_id // 0))
            )
          else . end
        )
      else . end;
    {
      name: .name,
      target: .target,
      enforcement: .enforcement,
      bypass_actors: (
        (.bypass_actors // [])
        | map({actor_id, actor_type, bypass_mode})
        | sort_by(.actor_type, (.actor_id | tostring), .bypass_mode)
      ),
      conditions: {
        ref_name: {
          include: ((.conditions.ref_name.include // []) | sort),
          exclude: ((.conditions.ref_name.exclude // []) | sort)
        }
      },
      rules: ((.rules // []) | map(norm_rule) | sort_by(.type))
    }
  ' "$file"
}

normalize_live_for_desired() {
  local desired_file="$1"
  local live_json="$2"
  jq -S --slurpfile desired "$desired_file" '
    ($desired[0].rules // []) as $drules
    | def desired_param_keys($t):
        ($drules | map(select(.type == $t) | .parameters // {}) | first // null);
    def norm_live_rule:
      .type as $t
      | (desired_param_keys($t)) as $dparams
      | if ($dparams != null and ($dparams | length) > 0) then
          {
            type: $t,
            parameters: (
              (.parameters // {})
              | with_entries(select(.key as $k | $dparams | has($k)))
              | if .required_status_checks? then
                  .required_status_checks |= (
                    map({context, integration_id})
                    | sort_by(.context, (.integration_id // 0))
                  )
                else . end
            )
          }
        elif ($dparams != null) then
          {type: $t}
        else
          .
        end;
    {
      name: .name,
      target: .target,
      enforcement: .enforcement,
      bypass_actors: (
        (.bypass_actors // [])
        | map({actor_id, actor_type, bypass_mode})
        | sort_by(.actor_type, (.actor_id | tostring), .bypass_mode)
      ),
      conditions: {
        ref_name: {
          include: ((.conditions.ref_name.include // []) | sort),
          exclude: ((.conditions.ref_name.exclude // []) | sort)
        }
      },
      rules: ((.rules // []) | map(norm_live_rule) | sort_by(.type))
    }
  ' <<<"$live_json"
}

fetch_ruleset_summaries() {
  gh api --paginate "${API_HEADERS[@]}" "repos/${REPO}/rulesets" | jq -s 'add // []'
}

EXISTING_JSON="$(fetch_ruleset_summaries)"

if [[ "$MODE" == "check" ]]; then
  DRIFT_COUNT=0
  for file in "${MANIFESTS[@]}"; do
    name="$(jq -r '.name' "$file")"
    rel_file="$(basename "$file")"
    mapfile -t match_ids < <(jq -r --arg name "$name" '.[] | select(.name == $name) | .id' <<<"$EXISTING_JSON")

    if [[ "${#match_ids[@]}" -eq 0 ]]; then
      echo "DRIFT [${rel_file}]: Ruleset '${name}' does not exist in ${REPO}."
      DRIFT_COUNT=$((DRIFT_COUNT + 1))
      continue
    fi

    if [[ "${#match_ids[@]}" -gt 1 ]]; then
      echo "DRIFT [${rel_file}]: Multiple rulesets named '${name}' found in ${REPO} (IDs: ${match_ids[*]})."
      DRIFT_COUNT=$((DRIFT_COUNT + 1))
      continue
    fi

    ruleset_id="${match_ids[0]}"
    live_detail="$(gh api "${API_HEADERS[@]}" "repos/${REPO}/rulesets/${ruleset_id}")"
    desired_norm="$(normalize_desired "$file")"
    live_norm="$(normalize_live_for_desired "$file" "$live_detail")"

    if [[ "$desired_norm" == "$live_norm" ]]; then
      echo "PASS [${rel_file}]: Ruleset '${name}' (ID ${ruleset_id}) matches manifest."
    else
      echo "DRIFT [${rel_file}]: Ruleset '${name}' (ID ${ruleset_id}) differs from manifest:"
      diff -u \
        --label "desired (${rel_file})" \
        --label "live (${REPO} ruleset #${ruleset_id})" \
        <(printf '%s\n' "$desired_norm") \
        <(printf '%s\n' "$live_norm") || true
      DRIFT_COUNT=$((DRIFT_COUNT + 1))
    fi
  done

  if [[ "$DRIFT_COUNT" -gt 0 ]]; then
    echo "Audit failed: ${DRIFT_COUNT} ruleset discrepancy(ies) detected in ${REPO}." >&2
    exit 1
  fi

  echo "Audit passed: all ${#MANIFESTS[@]} ruleset(s) in ${REPO} match committed manifests."
  exit 0
fi

if [[ "$MODE" == "apply" ]]; then
  for file in "${MANIFESTS[@]}"; do
    name="$(jq -r '.name' "$file")"
    rel_file="$(basename "$file")"
    mapfile -t match_ids < <(jq -r --arg name "$name" '.[] | select(.name == $name) | .id' <<<"$EXISTING_JSON")

    if [[ "${#match_ids[@]}" -gt 1 ]]; then
      die "Multiple rulesets named '${name}' already exist in ${REPO} (IDs: ${match_ids[*]}). Remove duplicates before applying."
    fi

    if [[ "${#match_ids[@]}" -eq 0 ]]; then
      created="$(gh api --method POST "${API_HEADERS[@]}" "repos/${REPO}/rulesets" --input "$file")"
      new_id="$(jq -r '.id' <<<"$created")"
      echo "CREATED [${rel_file}]: Ruleset '${name}' (ID ${new_id}) in ${REPO}."
    else
      ruleset_id="${match_ids[0]}"
      live_detail="$(gh api "${API_HEADERS[@]}" "repos/${REPO}/rulesets/${ruleset_id}")"
      desired_norm="$(normalize_desired "$file")"
      live_norm="$(normalize_live_for_desired "$file" "$live_detail")"

      if [[ "$desired_norm" == "$live_norm" ]]; then
        echo "UNCHANGED [${rel_file}]: Ruleset '${name}' (ID ${ruleset_id}) in ${REPO} is already up to date."
      else
        gh api --method PUT "${API_HEADERS[@]}" "repos/${REPO}/rulesets/${ruleset_id}" --input "$file" >/dev/null
        echo "UPDATED [${rel_file}]: Ruleset '${name}' (ID ${ruleset_id}) in ${REPO}."
      fi
    fi
  done

  echo "Apply complete for ${REPO}. Run with --check to verify zero drift."
  exit 0
fi

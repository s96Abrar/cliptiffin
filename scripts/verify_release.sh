#!/usr/bin/env bash
# The first job of release.yml, without any key: may the version in version.txt become a release?
# Needs GITHUB_SHA, GITHUB_REPOSITORY and GH_TOKEN, and the whole history with its tags.
# WAIT_MINUTES: how long to wait for checks that still run. Without it, not at all.
set -euo pipefail
cd "$(dirname "$0")/.."

fail() {
  echo "::error::$*"
  exit 1
}

version=$(tr -d '[:space:]' < version.txt)
[ -z "$(git tag --list "v$version")" ] || fail "$version is out already. A new release needs a new number in version.txt"
grep -q '[^[:space:]]' <<<"$(scripts/release_notes.sh)" || fail "docs/release/CHANGELOG.md says nothing under '## $version'"
grep -qxE '[0-9a-f]{64}' config/release-certificate.txt 2>/dev/null ||
  fail "config/release-certificate.txt with the fingerprint of the release key is missing (release plan section 7)"
python3 scripts/check_cacert.py --release

[ "$(git rev-parse HEAD)" = "$GITHUB_SHA" ] || fail "Another commit is checked out"
git merge-base --is-ancestor "$GITHUB_SHA" origin/main || fail "This commit is not on main"

# The newest run of each check, for exactly this commit.
until_then=$((SECONDS + ${WAIT_MINUTES:-0} * 60))
while :; do
  runs=$(gh api --paginate "repos/$GITHUB_REPOSITORY/commits/$GITHUB_SHA/check-runs?per_page=100" \
    --jq '.check_runs[] | "\(.name)=\(.conclusion // "running")"') || runs="" # no answer counts as not finished
  waiting=""
  for job in check release-build device; do
    answers=$(grep "^$job=" <<<"$runs" | sort -u || true)
    case "$answers" in
      "$job=success") ;;
      "" | "$job=running") waiting="$waiting $job" ;;
      *) fail "'$job' is not green for this commit: $answers. Run it again, then this one" ;;
    esac
  done
  [ -n "$waiting" ] || break
  [ "$SECONDS" -lt "$until_then" ] || fail "not finished for this commit:$waiting"
  echo "Waiting for:$waiting"
  sleep 30
done
echo "OK: $version is on main and its checks are green"

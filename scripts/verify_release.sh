#!/usr/bin/env bash
# The first job of release.yml, without any key: may this tag become a release?
# Needs TAG, GITHUB_SHA, GITHUB_REPOSITORY and GH_TOKEN, and the whole history.
set -euo pipefail
cd "$(dirname "$0")/.."

fail() {
  echo "::error::$*"
  exit 1
}

version=$(tr -d '[:space:]' < version.txt)
[ "$TAG" = "v$version" ] || fail "The tag is $TAG, version.txt says $version"
grep -qxF "## $version" docs/release/CHANGELOG.md || fail "docs/release/CHANGELOG.md has no line '## $version'"
grep -qxE '[0-9a-f]{64}' config/release-certificate.txt 2>/dev/null ||
  fail "config/release-certificate.txt with the fingerprint of the release key is missing (release plan section 7)"
python3 scripts/check_cacert.py --release

[ "$(git rev-parse HEAD)" = "$GITHUB_SHA" ] || fail "Another commit is checked out"
git merge-base --is-ancestor "$GITHUB_SHA" origin/main || fail "This commit is not on main"

# The newest run of each check, for exactly this commit.
runs=$(gh api --paginate "repos/$GITHUB_REPOSITORY/commits/$GITHUB_SHA/check-runs?per_page=100" --jq '.check_runs[] | "\(.name)=\(.conclusion)"')
for job in check release-build device; do
  answers=$(grep "^$job=" <<<"$runs" | sort -u || true)
  [ "$answers" = "$job=success" ] || fail "'$job' is not green for this commit: ${answers:-never ran}"
done
echo "OK: $TAG is on main and its checks are green"

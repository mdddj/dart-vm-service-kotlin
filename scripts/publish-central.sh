#!/usr/bin/env bash
# Builds the bundle Maven Central wants, signs every artifact, and uploads it to
# the Central Portal.
#
#   ./scripts/publish-central.sh            # build, sign, upload, wait
#   ./scripts/publish-central.sh --dry-run  # build and sign into build/central-bundle.zip
#
# Credentials come from ~/.central-portal.env (0600):
#   CENTRAL_USER       the Central Portal token's username (Account → Generate User Token)
#   CENTRAL_PASS       the token's password (a 36-character UUID)
#   GPG_KEY_ID         the signing key, e.g. 7F040722F20B32A4
#   GPG_PASSPHRASE     that key's passphrase (empty when the key has none)
#
# Signing uses the gpg CLI, not Gradle's signing plugin: the plugin needs a
# legacy secring.gpg, which GnuPG 2.1+ no longer keeps.
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${CENTRAL_ENV_FILE:-$HOME/.central-portal.env}"
DRY_RUN=0
[[ "${1:-}" == "--dry-run" ]] && DRY_RUN=1

if [[ -f "$ENV_FILE" ]]; then
	# shellcheck disable=SC1090
	set -a && . "$ENV_FILE" && set +a
fi

: "${GPG_KEY_ID:?GPG_KEY_ID is missing: set it in $ENV_FILE}"
for required in CENTRAL_USER CENTRAL_PASS; do
	if [[ "$DRY_RUN" == "0" && -z "${!required:-}" ]]; then
		echo "$required is missing: set it in $ENV_FILE" >&2
		exit 2
	fi
done

VERSION="$(sed -n 's/^version=//p' "$HERE/gradle.properties")"
GROUP="$(sed -n 's/^group=//p' "$HERE/gradle.properties")"
ARTIFACT="$(sed -n 's/^rootProject.name *= *"\(.*\)"/\1/p' "$HERE/settings.gradle.kts")"
BUNDLE="$HERE/build/central-bundle"
ARCHIVE="$HERE/build/central-bundle.zip"

echo "==> building $GROUP:$ARTIFACT:$VERSION"
cd "$HERE"
# Gradle's publish task writes into the repository directory without clearing it,
# so a previous version would ride along in the bundle and Central rejects the
# upload as a duplicate component ("already exists").
rm -rf "$BUNDLE"
./gradlew --no-daemon build publishAllPublicationsToBundleRepository

# <group>/<artifact>/<version>: the version directories sit five levels down.
versions="$(find "$BUNDLE" -mindepth 5 -maxdepth 5 -type d | wc -l | tr -d ' ')"
if [[ "$versions" != "1" ]]; then
	echo "the bundle holds $versions versions; it must hold one" >&2
	exit 1
fi

echo "==> signing with $GPG_KEY_ID"
signed=0
while IFS= read -r -d '' artifact; do
	case "$artifact" in
	*.asc | *.md5 | *.sha1 | *.sha256 | *.sha512 | *maven-metadata.xml) continue ;;
	esac
	gpg --batch --yes --pinentry-mode loopback \
		--passphrase "${GPG_PASSPHRASE:-}" \
		--local-user "$GPG_KEY_ID" \
		--detach-sign --armor --output "$artifact.asc" "$artifact"
	gpg --batch --verify "$artifact.asc" "$artifact" >/dev/null 2>&1
	signed=$((signed + 1))
done < <(find "$BUNDLE" -type f -print0)
echo "    signed $signed artifacts"

echo "==> zipping the bundle"
rm -f "$ARCHIVE"
(cd "$BUNDLE" && zip -q -r -X "$ARCHIVE" .)

if [[ "$DRY_RUN" == "1" ]]; then
	echo "dry run: $ARCHIVE is ready to upload by hand"
	exit 0
fi

echo "==> uploading to Central Portal"
response="$(curl --noproxy '*' --silent --show-error --fail-with-body \
	--user "$CENTRAL_USER:$CENTRAL_PASS" \
	--max-time 600 \
	--form "bundle=@$ARCHIVE" \
	"https://central.sonatype.com/api/v1/publisher/upload?name=$ARTIFACT-$VERSION&publishingType=AUTOMATIC")"
deployment="${response//\"/}"
echo "    deployment $deployment"

echo "==> waiting for validation and publishing"
deadline=$((SECONDS + 1800))
while ((SECONDS < deadline)); do
	# The status API answers 500 while it is still working on a deployment, and
	# the connection itself drops now and then: neither is an answer.
	state="$(curl --noproxy '*' --silent --show-error --max-time 40 \
		--user "$CENTRAL_USER:$CENTRAL_PASS" \
		"https://central.sonatype.com/api/v1/publisher/status?id=$deployment" || true)"
	if [[ -z "$state" ]]; then
		echo "    (no answer from the status API, retrying)"
		sleep 15
		continue
	fi
	echo "    $state"
	case "$state" in
	*'"deploymentState":"PUBLISHED"'*)
		printf '%s\n' "$state"
		exit 0
		;;
	*'"deploymentState":"FAILED"'*)
		printf '%s\n' "$state"
		echo "deployment failed: see central.sonatype.com/publishing/deployments" >&2
		exit 1
		;;
	esac
	sleep 15
done

echo "still validating after 30 minutes: check central.sonatype.com/publishing/deployments" >&2
exit 1

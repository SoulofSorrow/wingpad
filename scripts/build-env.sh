# Sourced by the Makefile: finds a JDK and the Android SDK, so that nothing has to be set before.
# With the argument "sdk", a missing SDK is an error.

is_jdk() { # path of a bin folder with a trailing slash, or nothing for PATH
	local major
	command -v "${1}javac" >/dev/null || return 1
	major=$("${1}java" -version 2>&1 | sed -n 's/.* version "\([0-9]*\).*/\1/p') || return 1
	[ "${major:-0}" -ge 17 ]
}

find_jdk() {
	local home
	if [ -n "${JAVA_HOME:-}" ] && is_jdk "$JAVA_HOME/bin/"; then return; fi
	unset JAVA_HOME
	if is_jdk ""; then return; fi
	for home in "${PROGRAMFILES:-/none}"/{"Eclipse Adoptium",Java,Microsoft,Zulu}/* \
		"${PROGRAMFILES:-/none}/Android/Android Studio/jbr" "$HOME"/.jdks/* "${JVM_DIR:-/usr/lib/jvm}"/*; do
		if is_jdk "$home/bin/"; then
			export JAVA_HOME="${home//\\//}"
			return
		fi
	done
	echo "JDK 17 or later not found. Install one (Windows: winget install EclipseAdoptium.Temurin.21.JDK) or set JAVA_HOME." >&2
	return 1
}

find_sdk() {
	local dir configured=""
	if [ -f local.properties ]; then
		configured=$(sed -n 's/^sdk\.dir=//p' local.properties | tr -d '\r' | sed 's/\\\(.\)/\1/g')
	fi
	for dir in "$configured" "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "${LOCALAPPDATA:-/none}/Android/Sdk" \
		"$HOME/Android/Sdk" "$HOME/Library/Android/sdk"; do
		if [ -n "$dir" ] && [ -d "$dir" ]; then
			export ANDROID_HOME="${dir//\\//}"
			unset ANDROID_SDK_ROOT
			PATH="$PATH:$(cygpath -u "$ANDROID_HOME" 2>/dev/null || echo "$ANDROID_HOME")/platform-tools"
			return
		fi
	done
	unset ANDROID_HOME ANDROID_SDK_ROOT
	[ "${1:-}" != sdk ] && return
	echo "Android SDK not found. Install it with Android Studio, or set sdk.dir in local.properties." >&2
	return 1
}

find_jdk && find_sdk "${1:-}"

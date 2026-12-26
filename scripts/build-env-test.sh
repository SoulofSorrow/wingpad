#!/bin/bash
# Checks which JDK and SDK scripts/build-env.sh picks, with fake installations.
set -eu
env_script=$PWD/scripts/build-env.sh
root=$(mktemp -d)
trap 'rm -rf "$root"' EXIT

fake_jdk() { # folder, version
	mkdir -p "$1/bin"
	printf '#!/bin/sh\necho "openjdk version \\"%s\\"" >&2\n' "$2" > "$1/bin/java"
	cp "$1/bin/java" "$1/bin/javac"
	chmod +x "$1/bin/java" "$1/bin/javac"
}

run() { # wanted output, script argument, variables
	local want=$1 arg=$2 got
	shift 2
	got=$(cd "$root/project" && env -u JAVA_HOME -u ANDROID_HOME -u ANDROID_SDK_ROOT \
		HOME="$root/home" PROGRAMFILES="$root/programs" LOCALAPPDATA="$root/local" JVM_DIR="$root/jvm" \
		PATH="$root/path/bin:/usr/bin:/bin" "$@" \
		bash -euc '. "$0" "$1"; echo "${JAVA_HOME:-PATH} ${ANDROID_HOME:-none}"' "$env_script" "$arg" 2>&1) || true
	got=${got//"$(cygpath -m "$root" 2>/dev/null || echo "$root")"/ROOT}
	got=${got//"$root"/ROOT}
	[[ $got == $want ]] || { echo "FAIL: wanted '$want', got '$got'"; exit 1; }
}

mkdir -p "$root/project" "$root/home"
fake_jdk "$root/path" 1.8.0_501
run '*JDK 17 or later*' ''

fake_jdk "$root/programs/Eclipse Adoptium/jdk-21" 21.0.13.1
run 'ROOT/programs/Eclipse Adoptium/jdk-21 none' ''
run 'ROOT/programs/Eclipse Adoptium/jdk-21 none' '' JAVA_HOME="$root/path"

fake_jdk "$root/own" 17
run 'ROOT/own none' '' JAVA_HOME="$root/own"

run '*Android SDK*' sdk ANDROID_HOME="$root/missing"
mkdir -p "$root/local/Android/Sdk" "$root/other sdk"
run '* ROOT/local/Android/Sdk' sdk ANDROID_HOME="$root/missing"
run '* ROOT/other sdk' sdk ANDROID_HOME="$root/other sdk"
printf 'sdk.dir=%s\n' "$root/other sdk" > "$root/project/local.properties"
run '* ROOT/other sdk' sdk

fake_jdk "$root/path" 25-ea
run 'PATH *' '' JAVA_HOME="$root/missing"
echo "build-env: ok"

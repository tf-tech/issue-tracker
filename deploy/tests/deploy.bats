#!/usr/bin/env bats
# Tests for the deployment script's logic. Everything that would touch the
# network is stubbed — these tests never reach a real host.

setup() {
  DEPLOY_DIR="${BATS_TEST_DIRNAME}/.."
  unset _LOG_LOADED _REMOTE_LOADED _BUILD_LOADED _PREFLIGHT_LOADED \
    _STACK_LOADED _VERIFY_LOADED

  # Sourcing the script defines its functions without running main, thanks to the
  # BASH_SOURCE guard at the bottom.
  source "${DEPLOY_DIR}/deploy.sh"

  # The script's own ERR/EXIT trap would fire on every deliberately failing call
  # and tear the test runner down with it.
  trap - SIGINT SIGTERM ERR EXIT
}

@test "parse_params applies the documented defaults" {
  parse_params

  [ "${REMOTE_TARGET}" = "rpi5-1" ]
  [ "${PUBLIC_HOST}" = "issue-tracker.raspi01.local" ]
  [ "${SKIP_TESTS}" = "false" ]
  [ "${DRY_RUN}" = "false" ]
}

@test "parse_params accepts a different target and host" {
  parse_params --target other-pi --public-host tracker.local

  [ "${REMOTE_TARGET}" = "other-pi" ]
  [ "${PUBLIC_HOST}" = "tracker.local" ]
}

@test "parse_params supports the short target flag" {
  parse_params -t short-pi

  [ "${REMOTE_TARGET}" = "short-pi" ]
}

@test "parse_params sets every skip flag" {
  parse_params --skip-tests --skip-mdns --skip-build --dry-run

  [ "${SKIP_TESTS}" = "true" ]
  [ "${SKIP_MDNS}" = "true" ]
  [ "${SKIP_BUILD}" = "true" ]
  [ "${DRY_RUN}" = "true" ]
}

# die() ends the process, which would take the test runner down with it, so the
# failing cases run in their own shell.
in_subshell() {
  run bash -c "source '${DEPLOY_DIR}/deploy.sh'; trap - ERR EXIT; $1"
}

@test "parse_params rejects an unknown option" {
  in_subshell "parse_params --nope"

  [ "${status}" -ne 0 ]
  [[ "${output}" == *"Unknown option: --nope"* ]]
}

@test "parse_params rejects an empty target" {
  in_subshell "parse_params --target ''"

  [ "${status}" -ne 0 ]
  [[ "${output}" == *"Missing value for --target"* ]]
}

@test "usage documents the options and exits successfully" {
  run usage

  [ "${status}" -eq 0 ]
  [[ "${output}" == *"--public-host"* ]]
  [[ "${output}" == *"--skip-tests"* ]]
  [[ "${output}" == *"Examples:"* ]]
}

@test "build_derive_tag returns the short revision" {
  run build_derive_tag

  [ "${status}" -eq 0 ]
  # Either "abc1234" or "abc1234-dirty", never empty.
  [[ "${output}" =~ ^[0-9a-f]{7,}(-dirty)?$ ]]
}

@test "build_describe_source names branch, revision and subject" {
  run build_describe_source

  [ "${status}" -eq 0 ]
  [[ "${output}" == *" @ "* ]]
  [[ "${output}" == *" — "* ]]
}

@test "resolve_public_names accepts the public host, the ip and localhost" {
  parse_params
  remote_run() { echo "192.168.1.242"; }

  resolve_public_names

  [ "${TARGET_ADDRESS}" = "192.168.1.242" ]
  [[ "${PUBLIC_HOSTS}" == *"issue-tracker.raspi01.local"* ]]
  [[ "${PUBLIC_HOSTS}" == *"192.168.1.242"* ]]
  [[ "${PUBLIC_HOSTS}" == *"localhost"* ]]
}

@test "resolve_public_names lists each host with and without the proxy port" {
  # A Host header carrying :80 must be accepted too, or the MCP endpoint
  # answers 421 for clients that send it.
  parse_params
  remote_run() { echo "10.0.0.5"; }

  resolve_public_names

  [[ "${PUBLIC_HOSTS}" == *"issue-tracker.raspi01.local:80"* ]]
  [[ "${PUBLIC_HOSTS}" == *"10.0.0.5:80"* ]]
}

@test "resolve_public_names builds origins with scheme but no port" {
  parse_params
  remote_run() { echo "10.0.0.5"; }

  resolve_public_names

  [ "${PUBLIC_ORIGINS}" = "http://issue-tracker.raspi01.local,http://10.0.0.5" ]
}

@test "resolve_public_names follows a custom public host" {
  parse_params --public-host tracker.local
  remote_run() { echo "10.0.0.5"; }

  resolve_public_names

  [[ "${PUBLIC_HOSTS}" == "tracker.local,tracker.local:80,"* ]]
  [[ "${PUBLIC_ORIGINS}" == "http://tracker.local,"* ]]
}

@test "build_locate_jar ignores the plain jar variant" {
  local libs="${BATS_TEST_TMPDIR}/backend/build/libs"
  mkdir -p "${libs}"
  touch "${libs}/backend-plain.jar" "${libs}/backend.jar"

  run build_locate_jar "${BATS_TEST_TMPDIR}"

  [ "${status}" -eq 0 ]
  [[ "${output}" == *"backend.jar" ]]
  [[ "${output}" != *"plain"* ]]
}

@test "build_locate_jar fails when nothing was built" {
  mkdir -p "${BATS_TEST_TMPDIR}/backend/build/libs"

  in_subshell "build_locate_jar '${BATS_TEST_TMPDIR}'"

  [ "${status}" -ne 0 ]
  [[ "${output}" == *"No runnable JAR"* ]]
}

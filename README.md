# mc-plugin-server-whitelist

**WhitelistBypass** is a Paper plugin that lets specific players join a
whitelisted server even when they are not on the whitelist. The server itself
always lets operators in; any other player is granted bypass if they hold the
`whitelist.bypass` permission, checked through a soft-depended Vault permission
provider.

## Install

1. Build or download `WhitelistBypass-<version>-<paper target>.jar`.
2. Put it in `plugins/` and start the server. A Vault-compatible permission
   plugin must be present and registered for non-op players to be granted
   bypass; without one, only operators get it. The provider is looked up at
   each login, so it may also be registered after the server has started.
3. Grant `whitelist.bypass` (default: `false`) to any player who should be
   allowed to join despite not being whitelisted.

This bypass covers only the whitelist. If the server is also full, the player
must get past the player limit as well: with the `fulljoin.bypass` permission
of FullJoinBypass (`mc-plugin-server-limit`), or as an operator whose
`ops.json` entry sets `bypassesPlayerLimit` to `true`.

It does not override other plugins: if one denies the player in the same check,
for example during maintenance, that denial stands, for operators too.
The one exception is a plugin that denies at `LOWEST` priority before this one
runs: for a bypass holder who is neither an operator nor on the whitelist, that
denial cannot be told apart from the whitelist's.

The bypass trusts the player UUID that Paper reports for the connection. Run
the server with `online-mode=true`, or behind a proxy that authenticates
players. With `online-mode=false`, a player who types the name of an operator
or bypass holder receives that player's UUID and therefore the bypass.

## Building

```
make test        # run the test suite
make build       # test and build a jar for the default Paper target
make build-all   # test and build a jar for every supported Paper target into dist/<target>/
make clean       # remove all build output
```

`make build-all` builds the targets in parallel; limit how many run at once with
`make build-all JOBS=2`. The supported Paper targets and their Java releases are
listed in the `PAPER_TARGETS` variable in the `Makefile`.

## Releases

`.forgejo/workflows/ci.yml` builds and tests every Paper version in the `Makefile` on each push to
`master`, pull request and `v*` tag. Pushes to `master` and pull requests that change no source or
Gradle files are skipped; the `paths` lists in the workflow say which files count. When all of them
pass, a push to `master` publishes snapshots of `dev.example:WhitelistBypass` to the Forgejo package
registry, such as `1.0.1-26.1-SNAPSHOT`. A tag such as `v1.0.0` publishes `1.0.0-26.1` and so on,
then creates a release without attached files. The version comes from the latest `v*` tag.
Publishing needs the Actions secret `PACKAGES_TOKEN`: an access token with the `write:package`
scope.

A tag also uploads each jar to Modrinth as a release. This needs the Actions variable `MODRINTH_PROJECT_ID` and the Actions secret
`MODRINTH_TOKEN`: a Modrinth token with the `CREATE_VERSION` scope. The Minecraft versions listed
for each jar are `game` in the workflow's `modrinth` job; update them when a new patch version is
supported. Without `MODRINTH_PROJECT_ID` the upload is skipped.

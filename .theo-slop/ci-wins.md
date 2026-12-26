# CI execution time

One job in `.github/workflows/ci.yml` runs `make test` once on Temurin 21.
It cancels superseded runs by ref and has a 15 minute timeout. All three
actions use release tags matching actions.lock. There is no Nix or Cargo
step, forced serial build, duplicate build or source build of tooling.

## One opportunity: cache Maven dependencies

The setup-java step omits caching. Use its built-in `cache: maven` with
`cache-dependency-path: deps.edn` so the key follows the CLI dependency
graph, including Kaocha. A hit can skip downloads into ~/.m2/repository.
The project has no pom.xml to use as the default key.

Cloud VM measurement for the 29 JARs on the test classpath, using
eight curl workers and SHA-256 checks from deps-lock.json, took
1.020350 s with an empty directory and 0.005686 s checking existing
files on a hit. The local saving was 1.014664 s. This excludes POMs,
runner queue time and remote cache transfer. Net Actions savings
remain unmeasured. Compare cold and warm step times before adoption.

Documentation only. WORKFLOW_ACTIONS_LOCK_NEEDED: no

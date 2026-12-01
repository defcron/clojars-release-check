# Clojars Release Check

Verify that a published Clojars release matches a JAR and POM you pinned before deployment. Clojars Release Check is a small Babashka CLI for Clojure projects that can run in an existing release job or from a maintainer's terminal.

```sh
bb clojars_check.clj example.edn > verification.json
```

The example downloads and hashes the live [Malli 0.20.3](https://clojars.org/metosin/malli/versions/0.20.3) JAR and POM. The example pins were captured independently with `curl` and `shasum -a 256`. For your own releases, compute pins from your approved local release artifacts and commit the EDN contract alongside your release configuration.

A pass exits 0. A hash mismatch exits 2, and unavailable evidence or invalid input exits 3. The JSON records the coordinate, version, expected and observed hashes for successful downloads, and any missing response or failed checks. Redirects are disabled, the host is fixed to Clojars, and each file is capped at 16 MiB. The checker reads bytes and never loads JARs or parses POM XML.

These checks establish whether the downloaded bytes match a trusted manifest. Keep the manifest separate from any upstream checksum downloaded during verification. Contact [Jeremy Carter](mailto:jeremy@jeremycarter.ca).

## Run the example in CI

The [example workflow](.github/workflows/verify-example.yml) pins Babashka and verifies the published Malli JAR and POM. It retains the JSON report on success or failure. To adapt it to a release job, replace `example.edn` with the contract you generated from your approved artifacts.

## Sponsor maintenance

Support Clojars Release Check maintenance through [GitHub Sponsors](https://github.com/sponsors/defcron).

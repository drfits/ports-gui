# Pull requests are disabled

This repository is a read-only mirror generated from the upstream development repository at
release time. Branches and pull requests are closed here; a merge would be wiped by the next
snapshot.

Send a change through an issue instead – see [CONTRIBUTING.md](CONTRIBUTING.md):

- describe the bug or the change and link a branch in your fork, or
- attach a patch (`git format-patch`) or a `.patch` URL.

## If a maintainer asked for this pull request

- [ ] One behaviour per pull request, with a test where the logic branches.
- [ ] `./mvnw -q verify` passes locally on macOS with JDK 25.
- [ ] No new runtime dependency without a stated purpose.
- [ ] UI strings left in `locales/messages.tsv`, not hand-edited in `messages*.properties`.

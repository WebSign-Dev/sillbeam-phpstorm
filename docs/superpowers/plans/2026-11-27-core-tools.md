# Doctor, Graph, module inspection and status widget

Port the VS Code command arguments, exit contracts, state/lifecycle and safe SVG semantics. No domain logic or graph engine. Core/VS Code stay read-only; no commits or pushes.

- [x] Regression tests for the official Doctor schema (including repeats/exit agreement), exact module identities, graph exits and safe/unsafe SVG.
- [x] Shared auxiliary service with independent generations/state/cancellation for Doctor, graph and inspection. Reuse active application, interpreter and trust policy. Synchronous invalidation from analysis lifecycle; clear stale documents/results.
- [x] Graph export uses an owned cache directory outside application sources, verifies non-symlink bounded SVG, cleans every output after loading, renders via native IDE SVGLoader in a dedicated read-only editor with zoom/scroll.
- [x] Native Doctor results view, module chooser, secondary actions and independent cancellation; read-only inspection editor tabs. Maintain compact main layout and EN/DE resources.
- [x] StatusBarWidget subscribes to shared project changes; display the architecture state/application and run checks on click like VS Code.
- [x] Test cancellation/stale ownership/cleanup/navigation and widget/editor/Doctor interactions; run full tests and plugin build and review.

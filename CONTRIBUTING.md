# Contributing to Aloft

Thanks for your interest in contributing to **Aloft** (`io.extendedweb.aloft`)!

## Prerequisites

- **JDK 25**
- **Apache Maven 3.9+**
- **Rust (`cargo` / `rustc`)** for `aloft-native-rs` and `aide`

## Development Workflow

1. Fork the repository and create a topic branch from `main`.
2. Build and verify all Java modules:
   ```bash
   mvn -B test
   ```
3. If you touch `aloft-native-rs` or `aide`, run the Rust test suites:
   ```bash
   cargo test --manifest-path aloft-native-rs/Cargo.toml
   cargo test --manifest-path aide/Cargo.toml
   ```
4. Keep commits focused, add unit/integration tests for new compiler, runtime, or module SDK features, and avoid committing build outputs (`target/`, `dist/`, `*.sqlite`, `node_modules/`).
5. Open a pull request describing what changed and how it was verified.

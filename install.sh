#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

echo "Building Aloft Java workspace (JDK 25 + Maven)..."
mvn -B install -DskipTests
mvn -q -f aloft-server/pom.xml dependency:build-classpath -Dmdep.outputFile=aloft-server/target/runtime.cp

if command -v cargo >/dev/null 2>&1; then
  echo "Building A.IDE (Rust release binary)..."
  cargo build --release --manifest-path aide/Cargo.toml
fi

chmod +x "$ROOT_DIR/bin/aloft"
echo ""
echo "Aloft installed cleanly!"
echo "Add to your PATH:"
echo "  export PATH=\"$ROOT_DIR/bin:\$PATH\""

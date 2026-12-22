#!/usr/bin/env sh
# Usage: ./build.sh [compile|test|demo|node|bench]   (needs only JDK 17+)
set -eu
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac --release 17 -Xlint:all -Werror -d out $(find src -name '*.java')
case "${1:-test}" in
  compile) ;;
  test) java -cp out cache.TestRunner ;;
  demo) java -cp out cache.demo.AppWiring ;;
  node) shift; java -cp out cache.node.CacheNodeServer "$@" ;;
  bench) java -cp out cache.bench.Benchmark ;;
  *) echo "usage: $0 [compile|test|demo|node|bench]" >&2; exit 2 ;;
esac

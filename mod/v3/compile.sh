#!/bin/bash
# compile.sh <work folder>   quick compile check; errors in <work>/errors.txt
cd "$1" && ./gradlew :app:compileFullDebugKotlin -PnuvioAppIdSuffix=.dev -Dorg.gradle.jvmargs="-Xmx6g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" -Pkotlin.daemon.jvmargs=-Xmx10g --console=plain -q > out.txt 2>&1; rc=$?
grep -E "^e:|went wrong" -A2 out.txt > errors.txt; echo "exit $rc, errors: $(grep -c '^e:' errors.txt)"; exit $rc

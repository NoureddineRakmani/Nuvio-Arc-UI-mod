# PG Prime

My own version of the Android TV app [Nuvio Arc](https://github.com/ysosrs123/NuvioTV-Fork), installed as a separate
app (`com.nuvio.tv.test.mod`) next to Nuvio and Nuvio Arc.

Arc's code is not kept here. At every build, `.github/workflows/build-my-nuvio.yml` downloads Arc's newest release
and puts my changes on it (`mod/v3/make.py`), then publishes PG Prime as a release of this repository; the app
updates itself from there.

Everything is in [`mod/`](mod/README.md). Licence: GPL-3.0, as Arc and NuvioTV ([LICENSE](LICENSE)).

# Helper targets for AWP34S.
# The firmware sources are prepared from the wp34s/ submodule by apply_patch.

app/src/main/cpp/decNumber: app/src/main/cpp/apply_patch app/src/main/cpp/WP34S_REVISION
	cd app/src/main/cpp && ./apply_patch

prepare: app/src/main/cpp/decNumber

clean:
	cd app/src/main/cpp && ./clean_patch
	-rm -fR app/build app/.cxx .gradle

.PHONY: prepare clean

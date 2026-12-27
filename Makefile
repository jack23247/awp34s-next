# Helper targets for AWP34S.
# The firmware sources are prepared from the wp34s/ submodule by patch/apply_patch.

app/src/main/cpp/decNumber: patch/apply_patch patch/WP34S_REVISION
	cd patch && ./apply_patch

prepare: app/src/main/cpp/decNumber

clean:
	cd patch && ./clean_patch
	-rm -fR app/build app/.cxx .gradle

signed:
	./build-signed

.PHONY: prepare clean signed

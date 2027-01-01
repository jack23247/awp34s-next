# Helper targets for AWP34S.
# The firmware sources are prepared from the wp34s/ submodule by patch/apply_patch.

app/src/main/cpp/decNumber: patch/apply_patch patch/WP34S_REVISION
	cd patch && ./apply_patch

prepare: app/src/main/cpp/decNumber

clean:
	./clean.sh

signed:
	./build-signed

.PHONY: prepare clean signed

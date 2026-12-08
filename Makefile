SHELL := /bin/sh

APK_OUT ?= dist
DOCKER ?= docker
COMPOSE ?= docker compose

.PHONY: help check-kvm docker-apk docker-test docker-stop clean

help:
	@echo "Targets:"
	@echo "  docker-apk   Build app-debug.apk into $(APK_OUT)/ (no emulator)"
	@echo "  docker-test  Build the APK, boot the emulator and run the smoke test"
	@echo "  docker-stop  Stop the emulator container"
	@echo "  clean        Remove build output, dist/ and artifacts/"

check-kvm:
	@test -e /dev/kvm || { \
		echo "ERROR: /dev/kvm is required to run the Android emulator." >&2; \
		echo "Enable hardware virtualization (KVM) and expose /dev/kvm to Docker." >&2; \
		exit 1; \
	}

# Exports only the APK from the scratch-based final stage.
docker-apk:
	mkdir -p "$(APK_OUT)"
	$(DOCKER) build --target apk --output type=local,dest="$(APK_OUT)" .

docker-test: check-kvm docker-apk
	$(COMPOSE) up --build --abort-on-container-exit --exit-code-from smoke-test

docker-stop:
	$(COMPOSE) down --remove-orphans

clean:
	rm -rf app/build .gradle "$(APK_OUT)" artifacts

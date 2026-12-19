# Mawqūtī — appli de salat (Kotlin + Compose)
# Tout se compile dans Docker ; seul adb (déjà présent) sert à installer sur le téléphone.

SHELL       := /bin/bash
.SHELLFLAGS := -o pipefail -c

IMG   := edu-android:1
NODE  := mcr.microsoft.com/playwright:v1.66.0-noble
CACHE := $(CURDIR)/tmp/cache
APK   := $(CURDIR)/build/mawquti.apk

RUN := docker run --rm -u $(shell id -u):$(shell id -g) \
	-e HOME=/cache/home -e GRADLE_USER_HOME=/cache/gradle \
	-e ANDROID_USER_HOME=/cache/home/.android -e GRADLE_OPTS=-Duser.home=/cache/home \
	-v $(CURDIR):/w -v $(CACHE):/cache -w /w/app $(IMG)

.PHONY: ref test apk release install clean

## Horaires de référence calculés par le code JavaScript d'origine (adhan-extended + al-azan)
ref:
	docker run --rm -u $(shell id -u):$(shell id -g) -e HOME=/tmp -e TZ=UTC -v $(CURDIR):/w -w /w $(NODE) \
		node tools/ref/gen.cjs tmp/ref/package tmp/ref-out/UTC

## Tests unitaires (dont la comparaison à la milliseconde avec la référence)
test:
	mkdir -p $(CACHE)/home $(CACHE)/gradle
	$(RUN) gradle --no-daemon -q testDebugUnitTest

## Compile l'APK dans build/mawquti.apk
apk:
	mkdir -p $(CACHE)/home $(CACHE)/gradle build
	$(RUN) gradle --no-daemon -q assembleDebug
	cp app/app/build/outputs/apk/debug/app-debug.apk $(APK)
	@echo "APK prêt : $(APK)"

## APK de version, signé (clé dans keystore/), dans ../release/mawquti/
VERSION := $(shell sed -n 's/.*versionName = "\(.*\)"/\1/p' app/app/build.gradle.kts)
RELEASE := $(CURDIR)/../release/mawquti/mawquti-$(VERSION).apk
release:
	@test -f keystore/keystore.properties || { echo "keystore/keystore.properties manquant"; exit 1; }
	mkdir -p $(CACHE)/home $(CACHE)/gradle $(dir $(RELEASE))
	$(RUN) gradle --no-daemon -q assembleRelease
	cp app/app/build/outputs/apk/release/app-release.apk $(RELEASE)
	@echo "APK de version : $(RELEASE)"

## Installe l'APK sur le téléphone branché en USB
install:
	adb install -r $(APK)

clean:
	rm -rf app/app/build app/build app/.gradle build

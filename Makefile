# Mawqūtī — appli de salat (Kotlin + Compose)
# Tout se compile dans Docker ; seul adb (déjà présent) sert à installer sur le téléphone.

SHELL       := /bin/bash
.SHELLFLAGS := -o pipefail -c

IMG   := edu-android:2
NODE  := mcr.microsoft.com/playwright:v1.66.0-noble
TMP    := $(abspath $(CURDIR)/../tmp/mawquti)
GRADLE := $(abspath $(CURDIR)/../tmp/gradle)
CACHE  := $(TMP)/cache
APK   := $(TMP)/mawquti.apk

RUN := docker run --rm -u $(shell id -u):$(shell id -g) \
	-e HOME=/cache/home -e GRADLE_USER_HOME=/gradle \
	-e ANDROID_USER_HOME=/cache/home/.android -e GRADLE_OPTS=-Duser.home=/cache/home \
	-v $(abspath $(CURDIR)/..):/m -v $(CACHE):/cache -v $(GRADLE):/gradle -w /m/mawquti/app $(IMG)

.PHONY: ref test apk release bundle install clean

## Horaires de référence calculés par le code JavaScript d'origine (adhan-extended + al-azan)
ref:
	docker run --rm -u $(shell id -u):$(shell id -g) -e HOME=/tmp -e TZ=UTC -v $(abspath $(CURDIR)/..):/m -w /m/mawquti $(NODE) \
		node tools/ref/gen.cjs ../tmp/mawquti/ref/package ../tmp/mawquti/ref-out/UTC

## Tests unitaires (dont la comparaison à la milliseconde avec la référence)
test:
	mkdir -p $(CACHE)/home $(GRADLE)
	$(RUN) gradle --no-daemon -q testDebugUnitTest

## Compile l'APK de test dans ../tmp/mawquti/mawquti.apk
apk:
	mkdir -p $(CACHE)/home $(GRADLE)
	$(RUN) gradle --no-daemon -q assembleDebug
	cp app/app/build/outputs/apk/debug/app-debug.apk $(APK)
	@echo "APK prêt : $(APK)"

## APK de version, signé (clé dans keystore/), dans ../release/mawquti/
VERSION := $(shell sed -n 's/.*versionName = "\(.*\)"/\1/p' app/app/build.gradle.kts)
RELEASE := $(CURDIR)/../release/mawquti/mawquti-$(VERSION).apk
release:
	@test -f keystore/keystore.properties || { echo "keystore/keystore.properties manquant"; exit 1; }
	mkdir -p $(CACHE)/home $(GRADLE) $(dir $(RELEASE))
	$(RUN) gradle --no-daemon -q assembleRelease
	cp app/app/build/outputs/apk/release/app-release.apk $(RELEASE)
	@echo "APK de version : $(RELEASE)"

## Paquet AAB pour Google Play, signé avec la même clé (clé d'importation), dans ../release/mawquti/
BUNDLE := $(CURDIR)/../release/mawquti/mawquti-$(VERSION).aab
bundle:
	@test -f keystore/keystore.properties || { echo "keystore/keystore.properties manquant"; exit 1; }
	mkdir -p $(CACHE)/home $(GRADLE) $(dir $(BUNDLE))
	$(RUN) gradle --no-daemon -q bundleRelease
	cp app/app/build/outputs/bundle/release/app-release.aab $(BUNDLE)
	@echo "AAB pour Google Play : $(BUNDLE)"

## Installe l'APK sur le téléphone branché en USB
install:
	adb install -r $(APK)

clean:
	rm -rf app/app/build app/build app/.gradle

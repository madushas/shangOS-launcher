Prebuilt APKs are local artifacts and are not committed: build them with ./build.sh debug|release|offline
(they land in dist/, which is git-ignored). The ones this folder used to describe were signed with a
throwaway DEV key, not the key ./build.sh creates on your machine; switching between them and your own
build needs `adb uninstall dev.madusha.shangos`, which clears settings.
shangos-release.apk: normal. shangos-offline.apk: no INTERNET permission. shangos-debug.apk: debuggable and slower; never benchmark with it.

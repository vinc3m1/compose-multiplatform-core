# Patched Compose Multiplatform 1.12.2 for iOS (Maven repository)

A Maven repository, served from this branch at
`https://raw.githubusercontent.com/vinc3m1/compose-multiplatform-core/maven/`, holding only the iOS
platform artifacts of Compose UI (`ui`) and its UIKit helpers (`ui-uikit`) from Compose Multiplatform
1.12.2 with two iOS text input fixes. Everything else, including the root `ui` and `ui-uikit`
modules and every Android, desktop and web artifact, stays JetBrains' official 1.12.2.

## Artifacts

Version `1.12.2-noodler.1`, group `org.jetbrains.compose.ui`:

- `ui-iosarm64`, `ui-iossimulatorarm64`
- `ui-uikit-iosarm64`, `ui-uikit-iossimulatorarm64`

Use all four together: the patched `ui` implements a protocol declared in the patched `ui-uikit`.
Each module's Gradle metadata is official 1.12.2's with only the module's own version changed: its
dependencies, constraints and owner (`ui:1.12.2`, `ui-uikit:1.12.2`) are unchanged, so a build swaps
in just these four.

## Source

Branch [`noodler/1.12.2`](https://github.com/vinc3m1/compose-multiplatform-core/tree/noodler/1.12.2):

- `5f017375d926c73f1937408601b6cb28c12a8812`, tag `v1.12.2` (the core of Compose Multiplatform 1.12.2)
- `7fe838b8e1e1091d4bf78dc0a0939aff3a61e438` Order reversed selections before handing them to UIKit
  ([CMP-10949](https://youtrack.jetbrains.com/issue/CMP-10949); backport of
  [#3504](https://github.com/JetBrains/compose-multiplatform-core/pull/3504))
- `4dd8985da71fdc2f2024eb495f8be2971b967666` Apply macOS text replacements in iOS apps on a Mac
  (implements UIKit's `replaceRange:withAnnotatedString:relativeReplacementRange:`)

Built on macOS 27 with Xcode 27.2 and JDK 21. Xcode 27 can't target iOS 13, which `CMPUIKitUtils`
asks for, so its static library was built for iOS 15.0 and later.

## Using it (Gradle, Kotlin DSL)

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository { maven("https://raw.githubusercontent.com/vinc3m1/compose-multiplatform-core/maven/") }
            filter {
                includeVersionByRegex("org\\.jetbrains\\.compose\\.ui", "ui(-uikit)?-ios(arm64|simulatorarm64)", ".*-noodler\\..*")
            }
        }
    }
}

// build.gradle.kts of the module with the iOS targets
val patchedComposeIos = setOf("ui-iosarm64", "ui-iossimulatorarm64", "ui-uikit-iosarm64", "ui-uikit-iossimulatorarm64")
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.compose.ui" && requested.name in patchedComposeIos && requested.version == "1.12.2") {
            useVersion("1.12.2-noodler.1")
        }
    }
}
```

## Rebuilding

From a checkout of `noodler/1.12.2`, with JDK 21 and the Android SDK:

```sh
export JAVA_HOME=<jdk 21> ANDROIDX_JDK21=<jdk 21> ANDROID_SDK_ROOT=<android sdk>
# Xcode 27 builds for iOS 15.0 or later.
printf 'IPHONEOS_DEPLOYMENT_TARGET = 15.0\n' > /tmp/cmp.xcconfig
export XCODE_XCCONFIG_FILE=/tmp/cmp.xcconfig
./gradlew :compose:ui:ui:iosSimulatorArm64Test   # optional: the iOS tests
./gradlew -Pjetbrains.publication.version.COMPOSE=1.12.2 \
  :compose:ui:ui:publishIosArm64PublicationToMavenRepository \
  :compose:ui:ui:publishIosSimulatorArm64PublicationToMavenRepository \
  :compose:ui:ui-uikit:publishIosArm64PublicationToMavenRepository \
  :compose:ui:ui-uikit:publishIosSimulatorArm64PublicationToMavenRepository
```

That publishes the four modules at 1.12.2, with official 1.12.2's dependencies, to `out/repository`.
Then copy them here under the new version with the script below, which renames the files, sets the
version in each POM and `.module` file list, and regenerates the checksums:

```sh
python3 relabel.py out/repository <this branch> org.jetbrains.compose.ui 1.12.2 1.12.2-noodler.N \
  ui-iosarm64 ui-iossimulatorarm64 ui-uikit-iosarm64 ui-uikit-iossimulatorarm64
```

<details>
<summary>relabel.py</summary>

```python
"""Copy Compose platform publications from a build repository into a Maven folder under a new version.

Only the module's own version changes: its dependencies, constraints and owner (the root module it
belongs to) keep the version they were built against, so the patched platform artifacts slot in
under official root modules. Checksums are regenerated.

usage: relabel.py <build-repo> <dest-repo> <group> <built-version> <new-version> <module>...
"""
import hashlib, json, os, re, shutil, sys

src, dest, group, old, new, *modules = sys.argv[1:]
gpath = group.replace(".", "/")
CHECKSUMS = ("md5", "sha1", "sha256", "sha512")


def rename(name):
    return re.sub(r"-" + re.escape(old) + r"(?=[.-])", "-" + new, name, count=1)


def write_checksums(path):
    data = open(path, "rb").read()
    for algo in CHECKSUMS:
        with open(f"{path}.{algo}", "w") as f:
            f.write(hashlib.new(algo, data).hexdigest())


for module in modules:
    sdir = os.path.join(src, gpath, module, old)
    ddir = os.path.join(dest, gpath, module, new)
    if os.path.exists(ddir):
        shutil.rmtree(ddir)
    os.makedirs(ddir)
    for name in sorted(os.listdir(sdir)):
        if name.rsplit(".", 1)[-1] in CHECKSUMS or name.endswith(".asc"):
            continue
        spath, dpath = os.path.join(sdir, name), os.path.join(ddir, rename(name))
        if name.endswith(".module"):
            meta = json.load(open(spath))
            assert meta["component"]["module"] != module, "expected a platform module with an owner"
            for variant in meta["variants"]:
                for f in variant.get("files", []):
                    f["name"], f["url"] = rename(f["name"]), rename(f["url"])
            with open(dpath, "w") as f:
                json.dump(meta, f, indent=2, ensure_ascii=False)
                f.write("\n")
        elif name.endswith(".pom"):
            pom = open(spath).read()
            head = re.compile(r"(<artifactId>" + re.escape(module) + r"</artifactId>\s*<version>)" + re.escape(old) + "(</version>)")
            pom, count = head.subn(lambda m: m.group(1) + new + m.group(2), pom)
            assert count == 1, f"{name}: project version not found"
            with open(dpath, "w") as f:
                f.write(pom)
        else:
            shutil.copyfile(spath, dpath)
        write_checksums(dpath)
    # A version listing, so the folder reads like any Maven repository.
    mdir = os.path.join(dest, gpath, module)
    versions = sorted(v for v in os.listdir(mdir) if os.path.isdir(os.path.join(mdir, v)))
    listed = "\n".join(f"      <version>{v}</version>" for v in versions)
    mpath = os.path.join(mdir, "maven-metadata.xml")
    with open(mpath, "w") as f:
        f.write(f"""<?xml version="1.0" encoding="UTF-8"?>
<metadata>
  <groupId>{group}</groupId>
  <artifactId>{module}</artifactId>
  <versioning>
    <latest>{new}</latest>
    <release>{new}</release>
    <versions>
{listed}
    </versions>
  </versioning>
</metadata>
""")
    write_checksums(mpath)
    print(module, sorted(os.listdir(ddir)))
```

</details>

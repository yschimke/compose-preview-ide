# Changelog

## [1.4.0](https://github.com/yschimke/compose-preview-ide/compare/v1.3.0...v1.4.0) (2026-12-19)


### Bug Fixes

* align Compose ABI to IntelliJ Platform 262 runtime and enforce ABI check ([#87](https://github.com/yschimke/compose-preview-ide/issues/87)) ([62d434e](https://github.com/yschimke/compose-preview-ide/commit/62d434ed7e1b5bb74ad6691623fac12bb57d5c75))

## [1.3.0](https://github.com/yschimke/compose-preview-ide/compare/v1.2.0...v1.3.0) (2026-12-01)


### Features

* split simulator plugin and publish both to JetBrains Marketplace ([#37](https://github.com/yschimke/compose-preview-ide/issues/37)) ([0894d0a](https://github.com/yschimke/compose-preview-ide/commit/0894d0a4f4523f7d203db73c70f82d378e05c663))


### Bug Fixes

* install the simulator plugin in the installed-IDE smoke test ([#43](https://github.com/yschimke/compose-preview-ide/issues/43)) ([b1bb45d](https://github.com/yschimke/compose-preview-ide/commit/b1bb45d787672ef7b5f882ffbc6ee30f55f75f8a))

## [1.2.0](https://github.com/yschimke/compose-preview-ide/compare/v1.1.0...v1.2.0) (2026-11-28)


### Features

* add Android Studio DeviceProvisionerPlugin for Compose Preview Simulator ([#35](https://github.com/yschimke/compose-preview-ide/issues/35)) ([960229a](https://github.com/yschimke/compose-preview-ide/commit/960229ae7702bc7d5cbbad180dd797c7c54570e9))

## [1.1.0](https://github.com/yschimke/compose-preview-ide/compare/v1.0.0...v1.1.0) (2026-11-01)


### Bug Fixes

* **deps:** update dependency org.junit.jupiter:junit-jupiter to v5.14.4 ([#13](https://github.com/yschimke/compose-preview-ide/issues/13)) ([3264da1](https://github.com/yschimke/compose-preview-ide/commit/3264da1163de8e34283e8da98ef13f79fdf6daf1))
* **deps:** update dependency org.kodein.di:kodein-di-jvm to v7.33.0 ([#14](https://github.com/yschimke/compose-preview-ide/issues/14)) ([e9cc8ac](https://github.com/yschimke/compose-preview-ide/commit/e9cc8ac222085b295d8a368ddecd14b86d93b8bd))
* pin compose-ui-builder to [#490](https://github.com/yschimke/compose-preview-ide/issues/490)'s squash commit on main ([#8](https://github.com/yschimke/compose-preview-ide/issues/8)) ([c9c0724](https://github.com/yschimke/compose-preview-ide/commit/c9c0724ddfb5d59cb701516e55be41bd6fef40dc))

## [1.0.0](https://github.com/yschimke/compose-preview-ide/compare/v1.0.0...v1.0.0) (2026-10-06)


### Features

* extract IntelliJ plugin from Compose UI Builder ([bff1f6e](https://github.com/yschimke/compose-preview-ide/commit/bff1f6e083d308066230b18fee22850c7bde8ec9))
* extract IntelliJ plugin from Compose UI Builder ([192cb84](https://github.com/yschimke/compose-preview-ide/commit/192cb849f41e05f656dbdeda8d7d8ebcde04b2d1))


### Bug Fixes

* pin compatible host shutdown and stable smoke theme ([5598e30](https://github.com/yschimke/compose-preview-ide/commit/5598e3053f35793f1a9ed6e6001a92d923b5036c))
* require an IDE with the matching Compose runtime ([a99424a](https://github.com/yschimke/compose-preview-ide/commit/a99424a360a508759f69a62caafa43181cceafe2))
* skip Studio account onboarding in smoke tests ([d43cf4f](https://github.com/yschimke/compose-preview-ide/commit/d43cf4f884a378c12dabe89c6bbed26b101e5ad6))
* stabilize IDE startup and host shutdown across coroutines versions ([69e505b](https://github.com/yschimke/compose-preview-ide/commit/69e505b4c8d9490a31349a7a015b28b3636af59b))
* stabilize installed IDE smoke tests and host shutdown ([91955fc](https://github.com/yschimke/compose-preview-ide/commit/91955fc6bfff5ec1411bf3ab071f9e7db6eb6aca))
* unblock Android Studio smoke test startup ([7c96dda](https://github.com/yschimke/compose-preview-ide/commit/7c96dda826727550b4aea33bc16712c10cb36509))


### Miscellaneous Chores

* reset independent IDE plugin version to 1.0.0 ([135ddb4](https://github.com/yschimke/compose-preview-ide/commit/135ddb41ba129c73da810005298bef7c13a32fd6))

## Changelog

Versions through 3.86.0 shipped with [Compose UI Builder](https://github.com/yschimke/compose-ui-builder/releases/tag/v3.86.0).

The first independent release is 1.0.0, resetting the version sequence for this repository.

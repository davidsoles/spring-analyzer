# Changelog

All notable changes to this project are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Planned

- Component wiring analysis
- Additional output formats

## [1.3.0] - 2026-12-09

### Added

- Spring scheduled task extraction: `@Scheduled`, `@Schedules`, composed
  annotations, inherited methods, and `@EnableScheduling` detection.
- Scheduled task table and CSV output via `--scheduled`.
- JSON schema version 3 with a `scheduledTasks` array and a `schedulingEnabled`
  flag.

## [1.2.0] - 2026-11-04

### Added

- Event publisher origin classification: `application`, `framework`, `external`,
  and `none`.
- Spring Boot lifecycle events are labeled as `framework` in table/JSON output.

## [1.1.0] - 2026-11-04

### Added

- Spring event extraction: `@EventListener`, `@TransactionalEventListener`,
  composed listener annotations, and `ApplicationEvent` subclasses.
- Event publisher detection for `publishEvent` and `multicastEvent`, including
  constructor/field-typed receivers and event factory return types.
- Event graph output with publishers and listeners grouped by event type.
- `--events` table and CSV output.
- JSON schema version 2 with an `events` array.
- Feature-based package layout: `common`, `endpoints`, and `events`; the root
  package now contains only `Main`.


## [1.0.0] - 2026-11-04

### Added

- Initial SpringAnalyzer release.
- REST endpoint extraction for Spring MVC controllers.
- Support for `@RestController`, `@Controller`, `@ResponseBody`, and all standard
  mapping annotations.
- Support for composed annotations, constants, inheritance, interfaces, nested
  controllers, multiple paths, and multiple HTTP verbs.
- Table, JSON, and CSV output.
- Versioned JSON envelope (`schemaVersion`, `scannerVersion`, `endpoints`).
- CLI filters for tests, MVC view methods, and absolute paths.
- Maven build with shaded executable JAR.

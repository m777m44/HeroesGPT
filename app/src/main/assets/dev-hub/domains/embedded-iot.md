<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Specialist engineering

# Embedded systems and IoT

Write software that interacts with hardware under constraints in timing, memory, power, connectivity, and update safety.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic programming and introductory digital electronics.
- A simulator or supported board; check voltage, wiring, and equipment requirements before connecting hardware.

## Learning path

1. Learn the board's execution model, GPIO, timers, serial communication, and memory limits in a simulator or simple setup.
2. Read sensor or peripheral documentation and implement explicit timeouts and error handling.
3. Add concurrency or an RTOS only when needed, then reason about interrupt behavior, shared state, and timing.
4. Design device identity, secure updates, telemetry, and recovery from power loss or network failure.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Arduino documentation](https://docs.arduino.cc/) | Documentation | Begin with board setup, language references, and approachable hardware examples. |
| [Zephyr documentation](https://docs.zephyrproject.org/latest/) | Documentation | Study an RTOS, supported boards, drivers, and embedded application concepts. |
| [ESP-IDF source](https://github.com/espressif/esp-idf) | Repository | Explore a vendor-supported development framework and device examples. |
| [Zephyr source](https://github.com/zephyrproject-rtos/zephyr) | Repository | Read embedded kernel, driver, and board-support implementations. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Sensor logger or simulator

Read a sensor or simulated peripheral and log timestamped measurements. Handle invalid readings and document wiring or simulation setup.

### Intermediate: Offline-capable device

Buffer measurements while disconnected, then transmit them without silent loss or duplication. Measure memory use and test reconnect behavior.

### Advanced: Recoverable device firmware

Implement a staged update or simulated update flow with version checks and recovery after interrupted power. Document device identity and secret provisioning.

## Readiness checklist

- [ ] Read a component's electrical and protocol limits before connecting it.
- [ ] Explain timing, memory, and interrupt constraints in your design.
- [ ] Demonstrate predictable recovery from disconnects, restarts, and interrupted writes.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Robotics and autonomous systems](../robotics/README.md)
- [Cybersecurity and application security](../security/README.md)
- [Networking and internet protocols](../networking/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.

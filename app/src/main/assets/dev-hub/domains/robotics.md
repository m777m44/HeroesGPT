<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Specialist engineering

# Robotics and autonomous systems

Combine sensing, state estimation, planning, and control in simulation before moving to carefully bounded physical behavior.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Programming, vectors, coordinate transforms, and introductory control concepts.
- A simulator first; physical robots require appropriate supervision and operating boundaries.

## Learning path

1. Learn robot coordinate frames, kinematics, sensor messages, and the distinction between commanded and observed motion.
2. Build a simulated robot with sensor inputs, transformations, and a simple closed-loop controller.
3. Add mapping, localization, or path planning with recorded datasets and measurable success criteria.
4. Test sensor loss, stale messages, collisions, and stop behavior in simulation before any controlled hardware trial.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [ROS 2 Jazzy documentation](https://docs.ros.org/en/jazzy/) | Documentation | Learn a specific ROS 2 distribution's concepts, tutorials, and communication tools. |
| [Gazebo documentation](https://gazebosim.org/docs/) | Documentation | Set up simulation and inspect physics, sensors, and integration guides. |
| [ROS 2 source workspace](https://github.com/ros2/ros2) | Repository | Explore the ROS 2 project's organization and source-development guidance. |
| [TurtleBot3 source](https://github.com/ROBOTIS-GIT/turtlebot3) | Repository | Read an educational robot platform's packages and supported workflows. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Simulated sensor dashboard

Display a robot's pose and sensor data with explicit coordinate frames and timestamps. Include a recorded scenario and setup instructions.

### Intermediate: Closed-loop navigation task

Navigate a simulated robot to targets while avoiding obstacles. Compare completion rate and control error across repeatable scenarios.

### Advanced: Failure-aware robot behavior

Add stop behavior for stale commands, sensor loss, or blocked paths. Validate bounded behavior in simulation and document hardware-trial requirements separately.

## Readiness checklist

- [ ] Explain every coordinate frame and time assumption used by the system.
- [ ] Separate perception uncertainty, planning decisions, and actuator commands.
- [ ] Demonstrate stop and recovery behavior under simulated sensor or communication failures.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Embedded systems and IoT](../embedded-iot/README.md)
- [Computer vision](../computer-vision/README.md)
- [Algorithms and data structures](../algorithms-data-structures/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.

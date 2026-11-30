# Gadgets & Gizmos Compute Module

The `Compute Module` is an upgrade module for the `Advanced Control Computer`.
When fully enabled, the `ACC` requires CPU, RAM, and SSD upgrades in order to retain and execute large graphs.
The `ACC` has a built in base level of CPU, RAM, and SSD storage to handle basic graphs standalone.

![Cluster](images/cluster.png)

## Contents

- [Getting Started](#getting-started)
- [Upgrades](#upgrades)
- [Resource Requirements](#resource-requirements)
- [Resource Overbudget Limitations](#resource-overbudget-limitations)

## Getting Started

To get started craft the `Compute Module`.

The `Compute Module` can be placed under an `Advanced Control Computer` as part of the `Ship Control Module + ACC` Multiblock. (Up to 5 modules tall)
This allows the `Advanced Control Computer` to access the upgrades in the stack directly.

For more advanced setups, you can create a `Data Center` by stacking `Compute Modules` into `Clusters`.
Clusters are multiblocks that pool all the upgrades from adjacent modules into one group.
You can use the `Contraption Network Linker` to link a cluster to any number of `Advanced Control Computers` to make use of the entire cluster and share the resource pool (Including persistant script storage on SSDs and Minidisks).

Clusters can have any number of upgrades, and no specific requirements for them, for example:
- 12 Compute Module Cluster with no CPU or RAM upgrades, filled with SSDs for mass storage.
- 23 Compute Module Cluster with 1 CPU, 16 RAM upgrades, and the rest filled with SSDs.
- Or any other valid configuration.

Each Compute module has 4 upgrade slots and 1 Minidisk slot.

| Slot 1 | Slot 2 | Slot 3 | Slot 4 | Slot 5 (Removable media)|
| --- | --- | --- | --- | --- |
| CPU or SSD | RAM or SSD | RAM or SSD | SSD only | Minidisk only |


## Upgrades

![Cluster](images/upgrades.png)

| Type | Tier | Description |
| --- | --- | --- |
| CPU | 1GHz | Entry level CPU upgrade, increases graph execution budget |
| CPU | 1GHz Dual Core | Mid level CPU upgrade, increases graph execution budget |
| CPU | 3.2GHz Quad Core | Top level CPU upgrade, increases graph execution budget |
| --- | --- | --- |
| RAM | 1GiB | Entry level RAM upgrade, increases node count |
| RAM | 2GiB | Mid level RAM upgrade, increases node count |
| RAM | 4GiB | Top level RAM upgrade, increases node count |
| --- | --- | --- |
| SSD | 512KiB | Entry level SSD upgrade, increases savable graph node count and adds Lua script persistent storage |
| SSD | 1MiB | Mid level SSD upgrade, increases savable graph node count and adds Lua script persistent storage |
| SSD | 2MiB | Top level SSD upgrade, increases savable graph node count and adds Lua script persistent storage |
| --- | --- | --- |
| Minidisk | --- | Removable media, used for sharing Lua scripts with other players or with CC:Tweaked |

## Resource requirements

| CPU | RAM | SSD |
| --- | --- | --- |
| Based on real load, live usage comes from the built-in runtime profiler and includes SCM cost and Lua Script cost. | 5MiB per node, 512KiB per wire. | 5KiB per node, Lua script size is real based on the size of the .lua file |

## Resource overbudget Limitations

| CPU | RAM | SSD |
| --- | --- | --- |
| Stops all graph execution when CPU load is > 100% (SCM automation schedules continue to run) | Prevents adding new nodes or wires to the graph when RAM usage > 100% | Denies graph saving when SSD fill is at or >100% |
# guidelines
- if you want to add a feature, ideally reach out with issues first so you don't end up submitting a pr i won't merge.

there are certain things i won't maintain and so i can't instantly merge either:
- new minecraft versions
- dedicated server functionality (which is not well supported and there is no intention for support to be a part of openboatutils itself as it is a client mod)

if you want to contribute something from the above list and you are able to maintain it yourself then please contact me.

# hard rules & other
i have rules for myself that openboatutils *must* follow, which you also need to account for when making contributions:
- *never* do any modifications from vanilla unless the server has sent a packet wanting this behaviour. this involves making sure that, if you add or change a setting, it properly resets, and that it's default behaviour matches vanilla.
- modifications have to work and be tested on the supported minecraft version (currently 26.3). This is a single-version project; keep Minecraft API references in Mojang names and implement changes in the shared source tree. Compatibility settings that reproduce older behavior still need to work on the current version.

this is open source software and i can't really tell you what not to do if you decide to fork, but please read the forking section below.

# forking
i make some opinionated decisions about how openboatutils should be, you are free to fork the project if you disagree but to avoid degrading compatibility please do not use the name openboatutils or the packet channel identifier `openboatutils:settings`. if you do this then the server will be unable to differentiate between which mod the client actually has installed and potentially lead to abusable differences in behaviours that the server would be unaware of. bumping the version identifier would not be enough because i am not going to intentionally step around version IDs that you use, they are all reserved for openboatutils.

this does not apply for forks you intend to merge back in to this repository, but please don't release builds for those either, because you potentially create version IDs that are ambiguous by doing that.

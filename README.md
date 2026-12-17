# SizeShift (Phase 1)

Shrink to ant size or grow into a giant. Minecraft 1.21.1, Fabric.

## Controls
- Hold **G** = grow, hold **H** = shrink, **J** = back to normal
- Or type `/size 0.1` (any number from 0.02 to 16), `/size grow`, `/size shrink`, `/size reset`
- Change the keys in Options > Controls > SizeShift

## Get your jar (no coding needed)
1. Make a free account at github.com and create a **New repository** (name it `sizeshift`, Public).
2. On the empty repo page click **uploading an existing file**.
3. Unzip this project, open the folder, select EVERYTHING inside (including the `.github` folder; if you can't see it, turn on "show hidden files") and drag it all into the GitHub page. Click **Commit changes**.
4. Click the **Actions** tab. A build starts by itself and takes about 3-5 minutes.
5. When it has a green check, click it, scroll to **Artifacts**, and download **SizeShift-mod**. Unzip it: the .jar inside is your mod.
6. Red X? Click the failed run, copy the red error text, and send it to Claude.

If `.github` won't upload: on your repo click **Add file > Create new file**, type `.github/workflows/build.yml` as the name (typing the slashes makes the folders), paste in the contents of that file from this project, and commit.

## Install (everyone playing needs all of these in their mods folder)
1. Fabric Loader for 1.21.1 (CurseForge/Modrinth app: make a new profile, pick Fabric + 1.21.1)
2. Fabric API
3. Pehkui (the Fabric version for 1.21.1)
4. The SizeShift jar
If the game says something else is missing (like Kanos Config), download that too.

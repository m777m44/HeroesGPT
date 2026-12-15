# Agent source audit and integration boundaries

The repositories below were fetched as shallow, blob-filtered reference clones for
inspection. A tree listing is not a functional integration or a security review.
Commit IDs identify the inspected snapshots; no assumption is made that every file
or feature has been ported.

| Reference | Commit | Tree files |
| --- | --- | ---: |
| m777m44/model-agent | 79025dbc256208af4ff19cd6e6ad79a3af59e7b1 | 94 |
| mostafahakem60/mh-agent | a75c23345aa0cb58d31b06be93eff253199ba608 | 816 |
| ghorbelhamdi/buddy-android | f2e4d02cffc09c2a875566a2b3ac2d81c47c0632 | 792 |
| m777m44/heroes-app | fd7d353df7d3f81461893b6b69c6f03de8817d52 | 123 |
| m777m44/heroes-gpt-simulator | 0c0def95ae24164ffa90574d780fb7285d8e1ff0 | 81 |
| m777m44/Gpt.Nader.heroes | 097f05db3b9cc7c7a242f13345b6627b7eff9f07 | 451 |
| m777m44/mahdiGPT | c33f579d0746e3380c62ed524a40a7ee17a35f25 | 28 |
| m777m44/github-mahdi | c4a0724075c4d0e7543baab4d7633c3f02abd99b | 162 |
| m777m44/shere-file-heroed | 89a13dc2d93068063e67609c2cd4da325050e2bf | 231 |
| m777m44/CHATE-MAHDI | 3ddb7ffd73165f85ae942dd29170418b125466ac | 120 |
| m777m44/vs-code-heroes | 5b980a9a6ef4eb96cfb05577fec5758c4fd26ac1 | 792 |
| m777m44/Ai-Agents-Heroes | db12623775cbb9a417434dea45db89ba4564a5a9 | 3439 |
| m777m44/mahdi-file-github | e58bcd3a4965956d2ae0a00518b799ac8fd2f00f | 1 |
| m777m44/Mahdi-editor | b166d2b345a122037da1b2537c28633a92f5b2f6 | 2326 |
| m777m44/Log-in-to-your-account | 48f0d31077f83e7fa869a53f4369b404bd536e02 | 1 |

## Findings and limitations

* ModeAgent is a separate native Android client; its screens and its remote service
  are not automatically runnable as part of HEROESGPT. There was no license file in
  the snapshot inspected. Do not import its implementation without confirming rights.
* MH Agent and Buddy Android are Apache-2.0 projects. Their license and copyright
  notices must be retained when code is redistributed. They do not become HEROES
  intellectual property merely by changing a label. MH Agent describes CLI, MCP,
  teams and local-model features that are not all implemented in HEROESGPT.
* Several m777m44 repositories report no SPDX license via GitHub; repository
  visibility alone does not establish redistribution rights. The existing
  `THIRD_PARTY_NOTICES.md` describes code and assets already bundled.
* HEROESGPT has a PRoot wrapper, CLI tool entry points and streamed events, but a
  successful shell syntax test does not prove every agent installs, authenticates,
  or runs on a physical Android device. Some agents require network access or a
  separately configured model. Antigravity is not silently substituted with OpenCode.
* Offline execution cannot be promised without a suitable model already installed;
  Android may interrupt or force-stop background work. A numeric quality score is
  not evidence of a successful build or a signed APK.

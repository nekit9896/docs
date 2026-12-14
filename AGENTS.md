# docs — точка входа

Центральная документация проекта автотестов **Гидроуклона** (СДКУ
«ЭВОСКАДА»). Карта содержания — `README.md`; канон правил агентов —
`.clinerules/` (ядро + paths-правила); канон скиллов — `skills/<имя>/SKILL.md`
(нативные скиллы Cline).

## Команды

```
python scripts/sync_clinerules.py           # синхронизировать правила и скиллы в кодовые репы
python scripts/sync_clinerules.py --check   # только сверить (без правок)
```

Запуск тестов и сборок из этого репозитория не требуется — он документационный.

## Смысловые папки

| Папка | Что там | Карта |
|---|---|---|
| `specs/` | дерево знаний (KB-*), кейсы (HY-*), трассировка | `specs/AGENTS.md` |
| `confluence/` | источник истины, НЕ ИЗМЕНЯТЬ | `confluence/AGENTS.md` |
| `decisions/` | журнал решений (D-серия) | `decisions/AGENTS.md` |
| `.clinerules/` | канон правил агентов (ядро + paths-правила) | — |
| `skills/` | канон скиллов: code-task, review, new-test-case, impact-sync | — |
| `meta/`, `plans/`, `real_repo_dump/` | журналы расхождений, планы, дампы кода | см. `README.md` |

## Синхронизация правил

Канон правил и скиллов группы — `.clinerules/` + `skills/`. После правок
канона запусти `scripts/sync_clinerules.py` — он скопирует правила в
`.clinerules/` и скиллы в `.cline/skills/` репозиториев `hydro-backend-tests`
и `sdku-test-tools` (ручные копии не делать).
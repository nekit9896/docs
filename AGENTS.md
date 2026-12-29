# docs — точка входа

Центральная документация проекта автотестов **Гидроуклона** (СДКУ «ЭВОСКАДА»).
Приватная зона владельца и агента. Карта содержания — `README.md`.

Навигация DSH: ядро — генерируемый `sdku_tests/AGENTS.md`, path-правила —
генерируемые `AGENTS.md` кодовых репозиториев; канон процесса и стандартов —
`docs/harness/` (правила и скиллы `docs/harness/skills/<имя>/SKILL.md`).
`.clinerules/` и `skills/` заморожены как legacy Cline — DSH их не использует.

## Команды

```
python docs/scripts/sync_harness.py           # разложить канон в AGENTS.md и .dsh/skills
python docs/scripts/sync_harness.py --check   # сверить без правок
python docs/scripts/validate_docs.py          # проверить ссылки, ID, front-matter, кейсы
```

Запуск тестов и сборок из этого репозитория не требуется — он документационный.

## Смысловые папки

| Папка | Что там | Карта |
|---|---|---|
| `harness/` | канон DSH-харнесса: ядро, path-правила репозиториев, скиллы, стандарты | `harness/core.md` |
| `scripts/` | `sync_harness.py` (раскладка канона), `validate_docs.py` | — |
| `specs/` | дерево знаний (KB-*), кейсы (HY-*), трассировка | `specs/AGENTS.md` |
| `system_analitics/` | ТЗ (системная аналитика) — первоисточник требований; карта `TZ-ID → класс → KB → HY-CALC → расхождения` | `system_analitics/INDEX.md` |
| `confluence/` | источник истины, НЕ ИЗМЕНЯТЬ | `confluence/AGENTS.md` |
| `decisions/` | журнал решений (D-серия) | `decisions/AGENTS.md` |
| `.clinerules/`, `skills/` | LEGACY Cline: заморожено, DSH не использует | — |
| `meta/`, `plans/`, `real_repo_dump/` | журналы расхождений, планы, дампы кода | см. `README.md` |
| `.specify/`, `specs/00x-*` | speckit: только крупные задачи `sdku-test-tools`; `001–003` — архив | см. канон |

## Синхронизация

Канон правил и скиллов — `docs/harness/`. После правок канона запусти
`python docs/scripts/sync_harness.py` (затем `--check`): он раскладывает
`sdku_tests/AGENTS.md`, `sdku_tests/.dsh/skills/` и path-правила `AGENTS.md`
кодовых репозиториев. Сгенерированные файлы руками не править.

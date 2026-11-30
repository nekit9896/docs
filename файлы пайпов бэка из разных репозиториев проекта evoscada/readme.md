ci/base/readme.md

# CI/CD Base Templates

Коллекция общих шаблонов для GitLab CI/CD pipeline проекта EVOSCADA.

## Структура

```
ci/base/
├── .cache.yml          # Шаблоны кэширования
├── .default.yml        # Глобальные настройки job
├── .rules.yml          # Шаблоны правил запуска
└── .variables.yml      # Глобальные переменные
```

## Обзор шаблонов

### `.variables.yml` — Глобальные переменные

**Назначение**: Определения всех глобальных переменных, доступных в pipeline.

**Основные переменные**:

| Переменная | Описание |
|------------|----------|
| `SCADA_GITLAB_RUNNER` | Тэг runner для выполнения job |
| `REGEX_RELEASE_VERSION` | РЭ для валидации релизных тэгов (v1.2.3) |
| `REGEX_RELEASE_BRANCH` | РЭ для валидации релизных веток (release/*.+) |
| `EVOSCADA_DOCKER_REPOSITORY` | URL Docker репозитория |
| `GITLAB_SERVER_URL` | URL GitLab сервера |
| `DOCKER_BUILD_IMAGE` | Образ для сборки Docker |
| `TEST_IMAGE` | Образ для тестирования |
| `LINT_IMAGE` | Образ для линтинга |

**Пример использования**:
```yaml
job:
  image: ${DOCKER_BUILD_IMAGE}
  variables:
    DOCKER_REPOSITORY: "${EVOSCADA_DOCKER_REPOSITORY}"
```

---

### `.default.yml` — Базовые настройки

**Назначение**: Глобальные настройки для всех job'ов.

**Основные настройки**:

| Настройка | Значение | Описание |
|-----------|----------|----------|
| `retry` | max: 2 | Повторный запуск при инфраструктурных сбоях |
| `timeout` | 60 minutes | Лимит времени выполнения |
| `interruptible` | true | Отмена старых pipelines при новых коммитах |
| `tags` | ${SCADA_GITLAB_RUNNER} | Тэги runners |
| `image` | ${DEFAULT_DOCKER_IMAGE} | Docker образ по умолчанию |

**Шаблон артефактов**:
```yaml
.artifacts-short:
  artifacts:
    when: always
    expire_in: 1 day
```

**Пример использования**:
```yaml
build:
  stage: build
  extends: [.default]
  script:
    - echo "Building..."
```

---

### `.rules.yml` — Правила запуска

**Назначение**: Шаблоны правил для определения условий запуска job.

**Доступные шаблоны**:

| Шаблон | Условия |
|--------|---------|
| `release-tag` | Только на релизных тэгах (v1.2.3) |
| `security-scan` | На main-ветке ИЛИ на релизных тэгах ИЛИ на релизных ветках |

**Пример использования**:
```yaml
security-scan:
  stage: scan
  extends: [.default]
  rules:
    - reference [.rules, security-scan]
```

---

### `.cache.yml` — Кэширование

**Назначение**: Шаблоны кэширования для различных технологий.

**Доступные шаблоны**:

| Шаблон | Технология | Описание |
|--------|------------|----------|
| `.cache-maven` | Maven | Кэш зависимостей (pull-push) |
| `.cache-maven-pull` | Maven | Только чтение кэша |
| `.cache-pnpm` | pnpm | Кэш store вместо node_modules |
| `.cache-npm` | npm | Кэш пакетов |

**Пример использования**:
```yaml
build:
  stage: build
  extends: [.cache-maven]

test:
  stage: test
  extends: [.cache-maven-pull]
  needs: [build]
```

---

## Пример полного pipeline

```yaml
stages:
  - lint
  - test
  - build
  - scan
  - deploy

variables:
  extends:
    - .variables.yml

include:
  - local: 'ci/base/.default.yml'
  - local: 'ci/base/.cache.yml'
  - local: 'ci/base/.rules.yml'

lint:
  stage: lint
  extends: [.default]
  script:
    - npm run lint

test:
  stage: test
  extends: [.default, .cache-npm]
  needs: [lint]
  script:
    - npm test

build:
  stage: build
  extends: [.default, .cache-npm]
  needs: [test]
  script:
    - npm run build

security-scan:
  stage: scan
  extends: [.default]
  rules:
    - reference [.rules, security-scan]
  script:
    - trivy fs .

deploy:
  stage: deploy
  extends: [.default]
  rules:
    - reference [.rules, release-tag]
  script:
    - echo "Deploying..."
  artifacts:
    extends: [.artifacts-short]
```

---

## Важные замечания

### Секреты и переменные
- Не храните секреты в `.gitlab-ci.yml`
- Используйте CI/CD Variables в GitLab для чувствительных данных
- Пиньте версии Docker образов для воспроизводимости

### Кэширование
- Ключ кэша должен указывать на lockfile (pom.xml, package-lock.yaml, pnpm-lock.yaml)
- Для job'ов только чтения используйте `*_pull` шаблоны
- Путь к кэшу должен быть внутри `CI_PROJECT_DIR`

### Правила запуска
- `security-check` выполняется на master-ветке, релизных ветках и тэгах
- `release-tag` выполняется только на релизных тэгах (v1.2.3)
- Используйте `reference [.rules, name]` для вызова шаблонов

### Артефакты
- По умолчанию артефакты сохраняются 1 день
- Используйте `.artifacts-short` для стандартного хранения
- Увеличивайте `expire_in` для важных артефактов
# Универсальные Docker-файлы (docker/)

В этой папке хранятся общесистемные, стандартизированные Docker-файлы и конфигурации оркестрации. 

## Архитектурный принцип папки
Запрещено создавать файлы под конкретные сервисы (например, `user-service.Dockerfile`). Все файлы в этой папке должны быть **универсальными (параметризованными)**. Специфика конкретного проекта (название артефакта, порты, базовые теги) передается из CI/CD пайплайна в виде аргументов сборки (`--build-arg`).

Переменные времени выполнения рантайма (такие как `JAVA_OPTS`) должны быть заложены в Dockerfile как `ENV`, но иметь дефолтное значение через `ARG`, чтобы их можно было легко переопределить как при сборке, так и при деплое.

---

## Порядок описания и структура файлов

Каждая конфигурация должна строго придерживаться следующей структуры сверху вниз:

1. **Глобальные аргументы (`ARG`):** Все изменяемые параметры (версии окружения, порты, пути) объявляются на самом верху файла с указанием дефолтных значений. 
2. **Базовый образ (`FROM`):** Использование проверерных ОПИКПО docker-образов (желательно на базе целевых ОС).
3. **Настройка рантайм-переменных (`ENV`):** Объявление переменных окружения (например, `JAVA_OPTS`), которые будут доступны приложению внутри запущенного контейнера.
4. **Настройка рабочей среды (`WORKDIR`):** Определение единой рабочей директории (например, `/app`).
5. **Контекст и зависимости (`COPY`):** Копирование конфигураций, зависимостей или готовых скомпилированных артефактов из CI/CD контекста.
6. **Сетевой уровень (`EXPOSE`):** Параметризованное объявление портов.
7. **Точка входа (`ENTRYPOINT` / `CMD`):** Запуск приложения в не-root режиме для обеспечения базовой безопасности. **Переменная `JAVA_OPTS` должна обязательно передаваться в строке запуска.**

---

## Примеры реализации Docker-файлов

### Пример 1: Стандартный подход (`standard-java.Dockerfile`)
* **Концепция:** Сборка `.jar` происходит на стороне CI/CD раннера, Docker только упаковывает готовый артефакт.

```dockerfile
# 1. Аргументы сборки (Интерфейс для CI/CD)
ARG BASE_IMAGE=evoscada-docker.artifacts...ru/redos7c/openjdk-17-headless:17-jre-redos
ARG APP_PORT=8080
ARG ARTIFACT_PATH 
ARG DEFAULT_JAVA_OPTS="-XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"

# 2. Базовый образ
FROM ${BASE_IMAGE}

# 3. Переменные окружения рантайма
ARG DEFAULT_JAVA_OPTS
ENV JAVA_OPTS=\${DEFAULT_JAVA_OPTS}

# 4. Безопасность (не-root пользователь)
RUN groupadd scada --gid 1000 && useradd --uid 1000 --gid scada --shell /sbin/nologin scada 
WORKDIR /app

# 5. Копирование собранного в CI/CD артефакта
ARG ARTIFACT_PATH
COPY \${ARTIFACT_PATH} app.jar

# Накатываем права для безопасного пользователя
RUN chown -R scada:scada /app
USER scada

# 6. Сетевые настройки
ARG APP_PORT
EXPOSE \${APP_PORT}

# 7. Запуск с поддержкой JAVA_OPTS
ENTRYPOINT ["sh", "-c", "java \${JAVA_OPTS} -jar app.jar"]
```

### Пример 2: Multi-stage подход (`multistage-java.Dockerfile`)
* **Концепция:** И компиляция исходного кода, и его финальная упаковка происходят внутри изолированных стадий (stages) самого Docker-контейнера.

```dockerfile
# 1. Аргументы сборки (Интерфейс для CI/CD)
ARG BUILDER_IMAGE=evoscada-docker.artifacts...ru/redos7c/openjdk-17:17-jdk-redos
ARG RUNNER_IMAGE_TAG=evoscada-docker.artifacts...ru/redos7c/openjdk-17-headless:17-jre-redos
ARG APP_PORT=8080
ARG DEFAULT_JAVA_OPTS="-XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"

# === ЭТАП 1: Сборка исходного кода (Stage: builder) ===
FROM ${BUILDER_IMAGE} AS builder
WORKDIR /build

# Кэшируем зависимости: копируем файлы конфигурации сборщика до кода
COPY pom.xml ./root/.m2

# Копируем исходный код и запускаем сборку
COPY src ./src
RUN ./mvn clean package -DskipTests -B

# === ЭТАП 2: Финальный рантайм-образ (Stage: runner) ===
FROM ${RUNNER_IMAGE}

# Настройка переменных окружения рантайма
ARG DEFAULT_JAVA_OPTS
ENV JAVA_OPTS=\${DEFAULT_JAVA_OPTS}

RUN groupadd scada --gid 1000 && useradd --uid 1000 --gid scada --shell /sbin/nologin scada
WORKDIR /app

# Забираем только готовый .jar файл из стадии builder
COPY --from=builder /build/target/*.jar app.jar

RUN chown -R scada:scada /app
USER scada

ARG APP_PORT
EXPOSE \${APP_PORT}

# Запуск приложения
ENTRYPOINT ["sh", "-c", "java \${JAVA_OPTS} -jar app.jar"]
```

---

##  Порядок документирования новых файлов
При добавлении нового Dockerfile (например, для фронта или java-сервисов) в эту папку:
1. Создайте параметризованный файл по структуре, описанной выше.
2. Добавьте его код и краткое описание в раздел **«Примеры реализации Docker-файлов»** в этом файле. Обязательно укажите, какие аргументы (`ARG`) должна передавать CI/CD джобы для успешной сборки и какие флаги рантайма доступны.


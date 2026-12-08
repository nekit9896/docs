### Логическая структура

```
Контроллеры
   - SessionController  # работа с Сессиями Плеера Гидроуклона
Сервисы
   - AlgoManager        # основная инкапсуляция приложения
Доступ к данным
   - EvoCore            # Работа с Платформой EVOSCADA делегирована этой библиотеке
   - EvoCoreDelegated   # Аналогично Evo-Core, но для Сессий Плеера Гидроуклона (переопределение некоторых методов)
Алгоритмы
   - KipHeadAlg        # Все пересчёты давлений в напоры
   - LuGravitySegsAlg  # Самотёки и перевальные точки
   - ...               # Алгоритмов много, все в папке Alg и реализуют Интерфейс BaseAlgorithm
```

### Принципы работы (архитектурный обзор)
Для работы сервиса нужна настройка окружения, как для типичного приложения [на основе evo-manager](https://bitbucket.dc-prod.tn.corp/projects/EVOSCADA/repos/evo-manager/browse).
Т.е. нужна настроенная Информационная Модель (вычитывается из **Redis**) и нужны оперативные данные (**Kafka**).
Для некоторых алгоритмов нужен доступ в **Clickhouse**.
Для создания Сообщений нужен доступ к сервису **[Alarm-Service](https://bitbucket.dc-prod.tn.corp/projects/EVOSCADA/repos/alarm-service/browse)**.

Старт оперативных рассчётов и Сессионных рассчётов производится методом
`AlgoManager.initBunchOfAlgorithms(Evo evo)`

Для оперативных данных передаётся стандартный объект с интерфейсом Evo (EvoCoreImpl).
Для сессионных данных передаётся всегда новый объект EvoCoreDelegated

initBunchOfAlgorithms() инициирует все алгоритмы.
Каждый алгоритм, как правило, подписывается на нужные ему сигналы и производит рассчёты по подписке. Существуют и интервальные рассчёты.
Для некоторых алгоритмов могут применяться настройки, такие настройки хранятся в Кафке наравне с оперативными данными. Например, интервал рассчётов, может быть то не задан, то поменяться.

Адресация на теги (сигналы) производится без учёта имени проекта. Обрабатываемый проект настраивается в параметрах приложения через переменные окружения.

#Копирование настройки и ИМ на спец-стенд
Для того, чтобы повторить настройку (tagValues) на локальном стенде, следует воспользоваться экспортом и импортом
Для Экспорта использовался
```
POST <impexphost>/tag-value/get-values?key=false&skipTimestamp=false
{
  "queries": [
    {
      "objectPattern": "TNSVHYDRO:.*",
      "parameterPattern": ".*"
    }
  ],
  "includeNotInitialized": false
}
```

Для импорта использовалось
```
PUT <impexphost>/tag-value
<бинарное сожержимое текстового файла>
```

Аналог через CURL внутри docker-контейнера приложения cspa-impexp
Экспорт
```
curl -k -X POST --location 'http://<impexphost>/tag-value/get-values' --header 'Content-Type: application/json' -d '{"items":[{"pattern":"TNSVHYDRO:.*"}]}' > /tmp/export.json
```
Импорт
```
curl -X 'PUT' -d @/tmp/export.json 'http://<impexphost>/tag-value?skipTimestamp=false' -H 'Content-Type: application/json'
```

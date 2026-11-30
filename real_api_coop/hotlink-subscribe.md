# Реальный трафик подписок /v2/hotlink (tag-monitor.html)

Источник: захват кадров страницы `tag-monitor.html` с тестового стенда,
предоставлен владельцем проекта 2026-11-26 (grilling-сессия по подпискам).
Служит источником фактов для `specs/knowledge/hmi-backend/websocket.md`
(KB-HMI-WS-001) и юнит-тестов `sdku-test-tools`.

## Поиск тегов (TAG_FIND)

Клиент ищет теги перед подпиской (в SDKU-клиенте FIND не используется —
контекст для понимания потока):

```json
{"cmd":"TAG_FIND","args":["TNSV:CKZL_LU___.State","TNSV:CKZL_LU___.State.ErrLinkCSPA","TNSV:PGGR_LU___.State.On"],"id":"3"}
```

(в реальном кадре ~50 имён тегов; сокращено)

## Подписка (SUBSCRIBE)

Реальный клиент шлёт подписку отдельными кадрами по одному тегу (так принято
на странице; сервер принимает и массив тегов в одном кадре — формат args
`["tag1","tag2"]`, см. KB-HMI-WS-001):

```json
{"cmd":"SUBSCRIBE","args":["TNSV:PGGR_LU___.State"]}
{"cmd":"SUBSCRIBE","args":["TNSV:PGGR_LU___.State.ErrLinkCSPA"]}
{"cmd":"SUBSCRIBE","args":["TNSV:PGGR_LU___.State.OnNPS"]}
```

## Ответ (SUB_ANSWER)

Сервер отвечает кадром `{"message_type":"SUB_ANSWER","message":[...]}` —
одним кадром по всем подпискам сессии (снимок последних значений, агрегация
`sample-time`; дубликаты записей возможны). Имена тегов в ответах —
`"<имя>:<атрибут>"`, обычно `:Value`. Записи с `"data": null` и `"error"` —
ошибки подписки по конкретному тегу:

```json
{"message_type":"SUB_ANSWER","message":[
  {"tag":"TNSV:CKZL_LU___.State.OnNPS:Value","data":{"value":false,"ts":0,"ts2":0,"invalid":true,"service":"local","user":null,"status":0},"error":null},
  {"tag":"TNSV:PGGR_LU___.State.On:Value","data":{"value":false,"ts":0,"ts2":0,"invalid":true,"service":"local","user":null,"status":0},"error":null},
  {"tag":"TNSV:MKUR_LU___.State","data":null,"error":"Tag has non-variable type for SUBSCRIBE"},
  {"tag":"TNSV:PGGR_LU___.State","data":null,"error":"Tag has non-variable type for SUBSCRIBE"}
]}
```

(в реальном кадре ~45 записей, включая дубликаты; сокращено)

## Полная таксономия per-tag ошибок SUB_ANSWER

По исходникам сервера (`real_repo_dump/hmi-backend`, L7694-L7707, L7743):

| error | Когда |
|---|---|
| `Tag not found for <cmd>` | тег не найден |
| `Tag access is forbidden for <cmd>` | тег не прошёл allow/forbidden-паттерны |
| `Tag has non-variable type for <cmd>` | тег не переменного типа (например, структура/папка) |
| `TagNotAvailable` | тег деактивирован (снят с топика) |
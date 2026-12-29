SessionsControllerApi
Базовый URL: http://localhost

Метод	HTTP-запрос	Описание
createSession	POST /v1/sessions/start	Создание сессии
freeSession	POST /v1/sessions/close/{id}	Закрытие сессии по её ID
getSessionInfo	GET /v1/sessions/{id}	Вывод информации о сессии по её ID
getSessionsList	GET /v1/sessions/list	Вывод перечня всех сессий
createSession
POST /v1/sessions/start

Создание сессии

Параметры
Имя	Тип	Описание	Примечания
SessionToServiceDTO	SessionToServiceDTO		обязательный
Ответ
Ответ без тела.

Авторизация
Не требуется.

HTTP-заголовки
Content-Type: application/json
Accept: не задан
freeSession
POST /v1/sessions/close/{id}

Закрытие сессии по её ID

Параметры
Имя	Тип	Описание	Примечания
id	Long		обязательный
Ответ
Boolean

Авторизация
Не требуется.

HTTP-заголовки
Content-Type: не задан
Accept: */*
getSessionInfo
GET /v1/sessions/{id}

Вывод информации о сессии по её ID

Параметры
Имя	Тип	Описание	Примечания
id	Long		обязательный
Ответ
SessionToServiceDTO

Авторизация
Не требуется.

HTTP-заголовки
Content-Type: не задан
Accept: */*
getSessionsList
GET /v1/sessions/list

Вывод перечня всех сессий

Параметры
Параметры не требуются.

Ответ
Map<String, String>

Авторизация
Не требуется.

HTTP-заголовки
Content-Type: не задан
Accept: */*
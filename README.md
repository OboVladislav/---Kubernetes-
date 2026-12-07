
# Sentiment API

Учебный проект по разработке, контейнеризации и развертыванию
Java-приложения в Kubernetes.

Приложение представляет собой REST API для анализа тональности
текста. Для классификации используется мультиномиальный наивный
байесовский классификатор, обученный на размеченных фразах.

Поддерживаются английский и русский языки, три класса тональности:
`positive`, `negative`, `neutral`.

## Стек технологий

- Java 21, Spring Boot, Maven
- JUnit 5
- Docker
- Kubernetes, Minikube, Helm
- Spring Boot Actuator, Prometheus, Grafana

## Структура проекта

| Каталог | Описание |
|---|---|
| `src/` | Исходный код приложения и тесты |
| `k8s/` | Манифесты Kubernetes и генератор нагрузки |
| `monitoring/` | Конфигурация Prometheus и Grafana |
| `scripts/` | Скрипты развертывания и тестирования |
| `evidence/` | Результаты проверок |

## 1. Подготовка окружения

Для запуска необходимы Docker Desktop, Minikube, kubectl и Helm.

Установка на Windows через PowerShell:

```powershell
winget install -e --id Docker.DockerDesktop
winget install -e --id Kubernetes.minikube
winget install -e --id Kubernetes.kubectl
winget install -e --id Helm.Helm
```

Перед запуском необходимо открыть Docker Desktop.
Отдельная установка Java и Maven не требуется.

## 2. Развертывание

### Автоматический запуск

Из корневой директории проекта:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\deploy.ps1
```

Скрипт запускает Minikube, собирает Docker-образ,
разворачивает приложение и устанавливает мониторинг.

### Ручной запуск

```powershell
minikube start --driver=docker --cpus=4 --memory=8192mb --nodes=2

minikube addons enable ingress
minikube addons enable metrics-server

docker build -t sentiment:1.0 .
minikube image load sentiment:1.0

kubectl apply -f k8s/app.yaml
```

Проверка состояния кластера:

```powershell
kubectl get nodes
kubectl -n sentiment get pods,svc,ingress,hpa
```

Приложение разворачивается с тремя репликами.
Для доступа используются Service типа LoadBalancer и Ingress.
HPA регулирует количество реплик в зависимости от загрузки CPU.

## 3. Проверка REST API

Для доступа к приложению через Ingress выполнить
в отдельном терминале:

```powershell
kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 8080:80
```

Эндпоинт:

```http
GET /api/sentiment?text=hello
```

Пример запроса:

```powershell
Invoke-RestMethod "http://localhost:8080/api/sentiment?text=hello"
```

Пример ответа:

```json
{
  "sentiment": "positive",
  "pod": "sentiment-6677fc55d9-sfjpk"
}
```

Имя пода возвращается для проверки балансировки запросов
между репликами.

### Тестирование

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\test-api.ps1
```

Скрипт проверяет три класса тональности, обработку
некорректного запроса и распределение запросов между подами.

Для доступа через LoadBalancer необходимо запустить:

```powershell
minikube tunnel
```

## 4. Мониторинг

При автоматическом развертывании мониторинг устанавливается
скриптом `deploy.ps1`.

Для ручной установки:

```powershell
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
helm repo update

helm upgrade --install prometheus prometheus-community/kube-prometheus-stack -n monitoring --create-namespace -f monitoring/values.yaml --wait --timeout 15m

kubectl apply -f monitoring/servicemonitor.yaml -f monitoring/dashboard.yaml
```

Метрики приложения доступны через `/actuator/prometheus`.

### Prometheus

```powershell
kubectl -n monitoring port-forward svc/prometheus-kube-prometheus-prometheus 9090:9090
```

Интерфейс: http://localhost:9090/targets

### Grafana

В отдельном терминале:

```powershell
kubectl -n monitoring port-forward svc/prometheus-grafana 3000:80
```

Интерфейс: http://localhost:3000

Логин: `admin`

Получение пароля:

```powershell
$encoded = kubectl -n monitoring get secret prometheus-grafana -o jsonpath='{.data.admin-password}'
[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($encoded))
```

В Grafana настроен дашборд `Sentiment API | Kubernetes`,
который отображает:

- количество запросов в секунду;
- задержку p95;
- результаты классификации;
- количество доступных реплик;
- потребление CPU и памяти.

При отсутствии дашборда его можно импортировать
из файла `monitoring/dashboard.json`.

## 5. Нагрузочное тестирование и HPA

Запуск генератора нагрузки:

```powershell
kubectl -n sentiment delete job sentiment-load --ignore-not-found
kubectl apply -f k8s/load.yaml
```

Наблюдение за масштабированием:

```powershell
kubectl -n sentiment get hpa -w
```

Проверка реплик и событий HPA:

```powershell
kubectl -n sentiment get deployment
kubectl -n sentiment describe hpa sentiment
kubectl top pods -n sentiment
```

Параметры HPA:

| Параметр | Значение |
|---|---|
| Минимальное количество реплик | 3 |
| Максимальное количество реплик | 6 |
| Целевая загрузка CPU | 60% |

Остановка нагрузки:

```powershell
kubectl -n sentiment delete job sentiment-load
```

После снижения нагрузки количество реплик возвращается
к исходному значению.

## 6. Результаты

В ходе тестирования получены следующие результаты:

| Показатель | Результат |
|---|---|
| Количество узлов Kubernetes | 2 |
| REST-тестирование | 4/4 PASS |
| Балансировка 30 запросов | 10/10/10 |
| Автоматическое масштабирование | 3 → 6 → 3 |
| Производительность | До 740 запросов/сек |
| Задержка p95 при повторном тесте | 1,1–2 мс |
| Prometheus Targets | 3/3 UP при базовой нагрузке |
| Размер Docker-образа | 168,57 МБ |

Все основные компоненты приложения успешно развернуты
и протестированы. Размер Docker-образа требует дальнейшей
оптимизации для достижения целевого значения менее 150 МБ.

## 7. Диагностика

Основные команды для проверки состояния приложения:

```powershell
minikube status
kubectl -n sentiment get pods
kubectl -n sentiment logs deployment/sentiment
kubectl -n sentiment describe hpa sentiment
kubectl -n monitoring get pods
```

## 8. Остановка проекта

Остановка кластера с сохранением данных:

```powershell
minikube stop
```

Полное удаление кластера:

```powershell
minikube delete
```

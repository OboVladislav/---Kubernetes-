# Sentiment API — Java / Minikube

Учебный проект: REST API анализа тональности, контейнеризация, 3 реплики, LoadBalancer, Ingress, HPA, Prometheus и Grafana. Модель — мультиномиальный наивный Байес с обучением на 18 небольших размеченных фразах (не mock). Классы positive/negative/neutral, английский и русский. Это учебная модель, не валидированная для реальных текстов. В ответе также имя пода для демонстрации балансировки. Текст запроса не логируется самим контроллером.

## 1. Windows: подготовка

В PowerShell (при необходимости от администратора):

```powershell
winget install -e --id Docker.DockerDesktop
winget install -e --id Kubernetes.minikube
winget install -e --id Kubernetes.kubectl
winget install -e --id Helm.Helm
```

Запустите Docker Desktop в режиме Linux containers, включите WSL 2; откройте новый PowerShell. Проверьте `docker info`, `minikube version`, `kubectl version --client`, `helm version`. Java/Maven отдельно не нужны для Docker-сборки. В задании указаны 4 CPU и 8192 MiB на узел; для двух узлов обеспечьте запас RAM и CPU в Docker/WSL. Если машина не позволяет, попробуйте `--cpus=2 --memory=4096mb --nodes=2`, зафиксируйте отличие. Не запускайте второй кластер поверх существующего с несовместимой конфигурацией; для изменения параметров используйте новый профиль либо удалите старый только после сохранения данных. Официальное руководство: https://minikube.sigs.k8s.io/docs/start/.

## 2. Запуск кластера и сборка

Из корня репозитория выполняйте по очереди:

```powershell
minikube start --driver=docker --cpus=4 --memory=8192mb --nodes=2
minikube status
kubectl get nodes -o wide
minikube addons enable ingress
minikube addons enable metrics-server
docker build -t sentiment:1.0 .
docker image ls sentiment
docker image inspect sentiment:1.0 --format '{{.Size}}'
minikube image load sentiment:1.0
kubectl -n ingress-nginx rollout status deployment/ingress-nginx-controller --timeout=300s
kubectl apply -f k8s/app.yaml
kubectl -n sentiment rollout status deployment/sentiment --timeout=300s
kubectl -n sentiment get pods,svc,ingress,hpa -o wide
kubectl -n sentiment get endpointslices
kubectl top nodes
kubectl top pods -n sentiment
```

Dockerfile multi-stage, Maven запускает JUnit, jlink сокращает JRE. Цель: размер менее 150 000 000 байт; фактическое значение обязательно проверьте. `minikube image load` переносит образ в кластер, `imagePullPolicy: Never` исключает попытку загрузить его из внешнего registry. При обновлении образа лучше сменить тег и в YAML, иначе перезапустите Deployment после загрузки нового образа. Если `ErrImageNeverPull`, проверьте образ на обоих узлах через `minikube ssh -n minikube -- docker images` и `minikube ssh -n minikube-m02 -- docker images` (при Docker runtime).

Вместо пошаговых команд можно запустить `powershell -ExecutionPolicy Bypass -File .\scripts\deploy.ps1` (включает мониторинг ниже). Не запускайте оба варианта подряд без необходимости.

## 3. Проверка REST, балансировки и Ingress

В отдельном PowerShell (держать открытым):

```powershell
minikube tunnel
```

В другом окне `kubectl -n sentiment get svc`. Для прямого доступа к LoadBalancer используйте назначенный EXTERNAL-IP и порт 80, если он доступен с хоста. В Windows с Docker драйвером адрес узла может быть недоступен. Для гарантированной проверки именно маршрутизации Ingress, а не одного пода, пробросьте порт контроллера:

```powershell
kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 8080:80
```

В третьем окне:

```powershell
curl.exe 'http://127.0.0.1:8080/api/sentiment?text=hello'
powershell -ExecutionPolicy Bypass -File .\scripts\test-api.ps1
```

Ожидается `sentiment=positive` и имя пода. Скрипт проверяет 3 класса и HTTP 400 и выводит распределение 30 запросов по подам. Если виден один под, проверьте endpoints и повторите тест без keep-alive или используйте in-cluster Job. Нельзя утверждать, что балансировка равномерна на основании нескольких запросов.

## 4. Мониторинг

```powershell
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
helm repo update
helm upgrade --install prometheus prometheus-community/kube-prometheus-stack -n monitoring --create-namespace -f monitoring/values.yaml --wait --timeout 15m
kubectl apply -f monitoring/servicemonitor.yaml -f monitoring/dashboard.yaml
kubectl -n monitoring get pods,svc,servicemonitor
```

ServiceMonitor выбирает Service в namespace sentiment, порт `http`, интервал 15 с, путь `/actuator/prometheus`. Метрики HPA поступают из Metrics Server, не из Prometheus. Для просмотра endpoint приложения пробросьте `kubectl -n sentiment port-forward svc/sentiment 8081:80`, затем `curl.exe http://127.0.0.1:8081/actuator/prometheus`. Этот проброс только для диагностики и не демонстрирует балансировку.

В двух отдельных окнах:

```powershell
kubectl -n monitoring port-forward svc/prometheus-kube-prometheus-prometheus 9090:9090
kubectl -n monitoring port-forward svc/prometheus-grafana 3000:80
```

Prometheus: http://127.0.0.1:9090/targets — найдите sentiment (3 endpoints UP до роста HPA). Запрос `up{namespace="sentiment"}`. Grafana: http://127.0.0.1:3000. Получите пароль из секрета (не фотографируйте и не коммитьте его):

```powershell
$encoded = kubectl -n monitoring get secret prometheus-grafana -o jsonpath='{.data.admin-password}'
[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($encoded))
```

Логин admin. Dashboards → Sentiment API | Kubernetes (автоматически загружается ConfigMap). При отсутствии импортируйте `monitoring/dashboard.json`, выберите источник Prometheus; если UID не совпадает, исправьте источник панелей. Дождитесь 1–2 минут сбора, создайте трафик. Панели: запросы/сек, p95, классы, доступные реплики, CPU, RAM. Для CPU и RAM требуется работа kubelet/cAdvisor. Не показывайте пустой dashboard как доказательство рабочего мониторинга.

## 5. HPA под нагрузкой

В одном окне:

```powershell
kubectl -n sentiment get hpa -w
```

В другом:

```powershell
kubectl -n sentiment delete job sentiment-load --ignore-not-found
kubectl apply -f k8s/load.yaml
kubectl -n sentiment get pods -w
```

Job генерирует только локальные запросы до 240 секунд. HPA: 3–6 реплик, цель 60% от CPU request 50m (30m на реплику). Масштабирование зависит от реальной нагрузки, метрики появляются не мгновенно. Если TARGETS `<unknown>`, проверьте metrics-server, `kubectl top pods -n sentiment`, `kubectl describe hpa -n sentiment sentiment`. Если 3 реплики остаются при CPU ниже порога, увеличьте нагрузку осторожно (например, 16 → 24 процессов) и повторите, не подменяйте результат. После проверки `kubectl -n sentiment delete job sentiment-load`; возвращение к 3 репликам может занять около 5 минут из-за стабилизации. Для фиксации результата `kubectl -n sentiment describe hpa sentiment` и `kubectl -n sentiment get events --sort-by=.lastTimestamp`.

## 6. Диагностика

- Docker daemon: открыть Docker Desktop, проверить `docker info`.
- Minikube: `minikube logs --problems`, `minikube status`, доступная RAM.
- Pod: `kubectl -n sentiment describe pod <pod>`, `kubectl -n sentiment logs <pod>`, `kubectl -n sentiment logs <pod> --previous`.
- Ingress: `kubectl -n ingress-nginx get pods`, `kubectl -n sentiment describe ingress sentiment`.
- Prometheus: `kubectl -n monitoring get servicemonitor sentiment -o yaml`, `/targets`, проверить selector и имя порта.
- HPA: `kubectl -n sentiment describe hpa sentiment`, `kubectl top pods -n sentiment`.

## 7. Что фотографировать для сдачи

Сохраните реальные скриншоты в evidence/ (Win+Shift+S), а затем вставьте их в отчет/презентацию. Файлы ниже — рекомендуемые названия, пока отсутствуют.

| Имя | Доказательство |
|---|---|
| 01-versions.png | версии Minikube, kubectl, Docker, Helm |
| 02-nodes.png | minikube start/status, два Ready nodes |
| 03-image.png | docker build, docker image ls и размер в байтах |
| 04-api.png | REST и тесты с результатами |
| 05-k8s.png | 3 Ready pods, Service LB, Ingress, HPA |
| 06-load.png | HPA до/во время нагрузки, увеличение replicas (если достигнуто) |
| 07-monitoring.png | работающие Prometheus/Grafana pods |
| 08-targets.png | Prometheus Targets UP |
| 09-dashboard.png | Grafana с реальным трафиком и данными |
| 10-diagnostics.png | ошибки и команды диагностики, если были |

`evidence/model-check.txt` — реальный вывод отдельно скомпилированного Java-классификатора; не является доказательством запуска Spring Boot или Minikube. Для воспроизведения проверки с JDK 21: `javac -encoding UTF-8 -d target/model-check src/main/java/demo/sentiment/SentimentModel.java scripts/ModelCheck.java` (создайте каталог заранее), `java -Dstdout.encoding=UTF-8 -cp target/model-check ModelCheck`.

## 8. GitHub

Создайте пустой public репозиторий (без README). Из корня:

```powershell
git init
git add .
git commit -m "Implement sentiment API and Kubernetes monitoring"
git branch -M main
git remote add origin https://github.com/<YOUR_LOGIN>/<REPO>.git
git push -u origin main
```

Если origin существует, `git remote set-url origin ...`. Добавьте ссылку на репозиторий в отчет. Не публикуйте секреты, kubeconfig, пароли. Остановка: `minikube stop` (данные сохраняются); `minikube delete` удалит кластер, только после сохранения доказательств.

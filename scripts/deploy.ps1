$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
function Run([scriptblock]$Command) {
    & $Command
    if ($LASTEXITCODE -ne 0) { throw "Command failed: $Command (exit $LASTEXITCODE)" }
}
Run { docker info }
Run { minikube start --driver=docker --cpus=4 --memory=8192mb --nodes=2 }
Run { minikube addons enable ingress }
Run { minikube addons enable metrics-server }
Run { docker build -t sentiment:1.0 . }
$size = [int64](docker image inspect sentiment:1.0 --format '{{.Size}}')
if ($LASTEXITCODE -ne 0) { throw 'Image inspection failed' }
Write-Host "Image size: $size bytes"
if ($size -ge 150000000) { Write-Warning 'Image exceeds the 150 MB criterion' }
Run { minikube image load sentiment:1.0 }
Run { kubectl -n ingress-nginx rollout status deployment/ingress-nginx-controller --timeout=300s }
Run { kubectl apply -f k8s/app.yaml }
Run { kubectl -n sentiment rollout status deployment/sentiment --timeout=300s }
Run { helm repo add prometheus-community https://prometheus-community.github.io/helm-charts --force-update }
Run { helm repo update }
Run { helm upgrade --install prometheus prometheus-community/kube-prometheus-stack -n monitoring --create-namespace -f monitoring/values.yaml --wait --timeout 15m }
Run { kubectl apply -f monitoring/servicemonitor.yaml -f monitoring/dashboard.yaml }
Run { kubectl get nodes -o wide }
Run { kubectl -n sentiment get pods,svc,ingress,hpa -o wide }
Run { kubectl -n monitoring get pods }

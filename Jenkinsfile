pipeline {
    agent any

    options {
        skipDefaultCheckout(true)
        timestamps()
        disableConcurrentBuilds()
        skipStagesAfterUnstable()
    }

    environment {
        IMAGE_NAME = 'shopcart'
        AWS_REGION = 'ap-south-1'
        AWS_ACCOUNT_ID = '913427211828'
        ECR_REPOSITORY = 'shopcart1'
        ECR_REGISTRY = '913427211828.dkr.ecr.ap-south-1.amazonaws.com'
    }

    stages {

        stage('Checkout Code') {
            steps {
                script {
                    def revision = checkout(scm)
                    env.SOURCE_BRANCH = revision.GIT_BRANCH
                    echo "Checked out ${env.SOURCE_BRANCH} at ${revision.GIT_COMMIT}"
                }
            }
        }

        stage('Verify Tools') {
            steps {
                bat 'java -version'
                bat 'mvn -version'
                bat 'docker version'
                bat 'kubectl version --client'
                powershell '''
                    $ErrorActionPreference = 'Stop'
                    $helm = Get-Command helm.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
                    if (-not $helm) { throw 'Helm is missing from the Jenkins agent PATH. Install Helm 4 for this agent or update its PATH and restart the agent.' }
                    Write-Host "Helm executable $($helm.Source)"
                    $version = helm version --short
                    if ($LASTEXITCODE -ne 0 -or $version -notlike 'v4.*') { throw 'Helm 4 is required' }
                    Write-Host $version
                '''
            }
        }

        stage('Maven Build and Test') {
            steps {
                bat 'mvn clean verify'
            }
            post {
                always {
                    junit 'target/surefire-reports/*.xml'
                }
            }
        }

        stage('SonarQube Analysis and Quality Gate') {
            steps {
                withCredentials([
                    string(
                        credentialsId: 'sonar-token',
                        variable: 'SONAR_TOKEN'
                    )
                ]) {
                    bat '''
                    @echo off
                    mvn org.sonarsource.scanner.maven:sonar-maven-plugin:sonar ^
                    -Dsonar.projectKey=shopcart ^
                    -Dsonar.host.url=http://127.0.0.1:9000 ^
                    -Dsonar.coverage.jacoco.xmlReportPaths=target/site/jacoco/jacoco.xml ^
                    -Dsonar.qualitygate.wait=true ^
                    -Dsonar.qualitygate.timeout=300
                    '''
                }
            }
        }


        stage('Verify Artifact') {
            steps {
                bat 'dir target\\*.jar'
            }
        }

        stage('Docker Build') {
            steps {
                bat 'docker build -t %IMAGE_NAME%:%BUILD_NUMBER% .'
            }
        }

        stage('Verify Docker Image') {
            steps {
                bat 'docker image inspect %IMAGE_NAME%:%BUILD_NUMBER%'
            }
        }

        stage('Trivy Security Scan') {
            steps {
                powershell '''
                    $ErrorActionPreference = "Stop"

                    $Image = "$($env:IMAGE_NAME):$($env:BUILD_NUMBER)"
                    $ScanDir = Join-Path $env:TEMP "trivy-$([guid]::NewGuid())"

                    New-Item -ItemType Directory -Path $ScanDir | Out-Null

                    try {
                        docker save -o "$ScanDir\\shopcart.tar" $Image

                        if ($LASTEXITCODE -ne 0) {
                            throw "Docker image export failed"
                        }

                        Write-Host "Scanning HIGH and CRITICAL vulnerabilities"

                        docker run --rm `
                            -v "$($ScanDir):/scan:ro" `
                            -v trivy-cache:/root/.cache/trivy `
                            ghcr.io/aquasecurity/trivy:0.77.0 `
                            image --input /scan/shopcart.tar `
                            --scanners vuln `
                            --severity 'HIGH,CRITICAL'

                        if ($LASTEXITCODE -ne 0) {
                            throw "Trivy scan failed"
                        }

                        Write-Host "Checking critical vulnerabilities"

                        docker run --rm `
                            -v "$($ScanDir):/scan:ro" `
                            -v trivy-cache:/root/.cache/trivy `
                            ghcr.io/aquasecurity/trivy:0.77.0 `
                            image --input /scan/shopcart.tar `
                            --scanners vuln `
                            --severity CRITICAL `
                            --exit-code 1

                        if ($LASTEXITCODE -ne 0) {
                            throw "Critical vulnerability detected or scan failed"
                        }
                    }
                    finally {
                        Remove-Item -LiteralPath $ScanDir -Recurse -Force
                    }
                '''
            }
        }

        stage('Verify AWS Access') {
            steps {
                bat 'aws --version'
                bat 'aws sts get-caller-identity'
            }
        }

        stage('ECR Login') {
            steps {
                bat '''
                @echo off
                aws ecr get-login-password --region %AWS_REGION% | docker login --username AWS --password-stdin %ECR_REGISTRY%
                '''
            }
        }

        stage('Docker Tag') {
            steps {
                bat '''
                docker tag %IMAGE_NAME%:%BUILD_NUMBER% %ECR_REGISTRY%/%ECR_REPOSITORY%:%BUILD_NUMBER%
                '''
            }
        }

        stage('Push Image to ECR') {
            steps {
                bat '''
                docker push %ECR_REGISTRY%/%ECR_REPOSITORY%:%BUILD_NUMBER%
                '''
            }
        }

        stage('Upgrade ShopCart with Helm') {
            when {
                expression {
                    return env.SOURCE_BRANCH in ['origin/feature/jenkins-pipeline', 'feature/jenkins-pipeline', 'refs/remotes/origin/feature/jenkins-pipeline']
                }
            }
            steps {
                powershell '''
                    $ErrorActionPreference = 'Stop'
                    $ns = 'shopcart-dev'
                    $release = 'shopcart-helm'
                    $cluster = 'shopcart-dev-eks'
                    $chart = './charts/shopcart'
                    $tempDir = Join-Path $env:TEMP ("helm-cd-" + [guid]::NewGuid())
                    New-Item -ItemType Directory -Path $tempDir | Out-Null
                    $env:KUBECONFIG = Join-Path $tempDir 'config'
                    try {
                        $account = aws sts get-caller-identity --query Account --output text
                        if ($LASTEXITCODE -ne 0 -or $account -ne $env:AWS_ACCOUNT_ID) { throw 'AWS identity check failed' }
                        aws eks update-kubeconfig --name $cluster --region $env:AWS_REGION --kubeconfig $env:KUBECONFIG
                        if ($LASTEXITCODE -ne 0) { throw 'Failed to load the EKS configuration' }
                        $digest = aws ecr describe-images --region $env:AWS_REGION --repository-name $env:ECR_REPOSITORY --image-ids "imageTag=$env:BUILD_NUMBER" --query 'imageDetails[0].imageDigest' --output text
                        if ($LASTEXITCODE -ne 0 -or $digest -notmatch '^sha256:[a-f0-9]{64}$') { throw 'Cannot resolve ECR digest' }
                        $image = "$($env:ECR_REGISTRY)/$($env:ECR_REPOSITORY)@$digest"
                        $state = helm status $release -n $ns -o json
                        if ($LASTEXITCODE -ne 0) { throw 'Jenkins cannot read the existing shopcart-helm release. Check context and permissions.' }
                        $previous = ($state -join ' ' | ConvertFrom-Json)
                        if ($previous.info.status -ne 'deployed') { throw 'Resolve the existing Helm release status before upgrading' }
                        Write-Host "Starting from revision $($previous.version). Deploying $image"
                        $options = @('-n', $ns, '-f', "$chart/values-dev.yaml", '--set-string', "image=$image")
                        helm lint $chart --strict @options
                        if ($LASTEXITCODE -ne 0) { throw 'Helm lint failed' }
                        # Only upgrade this existing dev release. Never adopt the original shopcart resources.
                        helm upgrade $release $chart @options --reset-values '--dry-run=server' --hide-secret | Out-Null
                        if ($LASTEXITCODE -ne 0) { throw 'Helm server dry run failed' }
                        helm upgrade $release $chart @options --reset-values '--wait=watcher' '--timeout=5m' --rollback-on-failure
                        if ($LASTEXITCODE -ne 0) {
                            helm history $release -n $ns --max 5
                            throw 'Helm upgrade failed. Check history and verify the rollback result.'
                        }
                        kubectl rollout status "deployment/$release" -n $ns '--timeout=90s'
                        if ($LASTEXITCODE -ne 0) { throw 'Post-upgrade rollout verification failed. Inspect the release.' }
                        $raw = kubectl get "deployment/$release" -n $ns -o json
                        if ($LASTEXITCODE -ne 0) { throw 'Unable to verify live Deployment' }
                        $deployment = ($raw -join ' ' | ConvertFrom-Json)
                        $app = @($deployment.spec.template.spec.containers | Where-Object { $_.name -eq 'shopcart' })
                        if ($app.Count -ne 1 -or $app[0].image -ne $image -or $deployment.spec.replicas -lt 1 -or
                            $deployment.status.availableReplicas -ne $deployment.spec.replicas) {
                            throw 'Post-upgrade image or availability check failed. Inspect the release.'
                        }
                        Write-Host "Verified $release in $ns running $image"
                    } finally {
                        Remove-Item -LiteralPath $tempDir -Recurse -Force
                    }
                '''
            }
        }
    }

    post {
        success {
            echo "Published build ${env.BUILD_NUMBER}. Only feature/jenkins-pipeline upgrades shopcart-helm."
        }
        failure {
            echo 'Check the failed stage and Helm history before retrying.'
        }
    }
}

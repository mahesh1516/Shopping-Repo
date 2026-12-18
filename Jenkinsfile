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

        stage('Deploy and verify ShopCart on EKS') {
            when {
                expression {
                    return env.SOURCE_BRANCH in ['origin/feature/jenkins-pipeline', 'feature/jenkins-pipeline', 'refs/remotes/origin/feature/jenkins-pipeline']
                }
            }
            steps {
                powershell '''
                    $ErrorActionPreference = 'Stop'
                    $ns = 'shopcart-dev'
                    $cluster = 'shopcart-dev-eks'
                    $repo = "$($env:ECR_REGISTRY)/$($env:ECR_REPOSITORY)"
                    $tmp = Join-Path $env:TEMP ("shopcart-" + [guid]::NewGuid())
                    New-Item -ItemType Directory -Path $tmp | Out-Null
                    $env:KUBECONFIG = Join-Path $tmp 'config'
                    $patchFile = Join-Path $tmp 'image.json'
                    $utf8 = [System.Text.UTF8Encoding]::new($false)

                    function Read-ShopCart {
                        $raw = kubectl get deployment/shopcart -n $ns -o json '--request-timeout=20s'
                        if ($LASTEXITCODE -ne 0) { throw 'Cannot read shopcart Deployment' }
                        return ($raw -join ' ' | ConvertFrom-Json)
                    }

                    function Set-ShopCartImage($before, $image, $dryRun) {
                        # Atomic checks prevent overwriting a concurrent change.
                        $path = '/spec/template/spec/containers/0'
                        $ops = @(
                            @{op='test'; path='/metadata/uid'; value=$before.metadata.uid}
                            @{op='test'; path='/metadata/generation'; value=$before.metadata.generation}
                            @{op='test'; path="$path/name"; value='shopcart'}
                            @{op='test'; path="$path/image"; value=$before.spec.template.spec.containers[0].image}
                            @{op='replace'; path="$path/image"; value=$image}
                        )
                        [IO.File]::WriteAllText($patchFile, (ConvertTo-Json -InputObject $ops -Depth 6), $utf8)
                        $raw = kubectl patch deployment/shopcart -n $ns '--type=json' --patch-file $patchFile "--dry-run=$dryRun" -o json '--request-timeout=30s'
                        if ($LASTEXITCODE -ne 0) { throw "Patch failed ($dryRun). Inspect the live Deployment before retrying." }
                        return ($raw -join ' ' | ConvertFrom-Json)
                    }

                    function Confirm-ShopCart($expected) {
                        kubectl rollout status deployment/shopcart -n $ns '--timeout=240s'
                        if ($LASTEXITCODE -ne 0) { throw 'Rollout did not complete' }
                        $live = Read-ShopCart
                        if ($live.metadata.uid -ne $expected.metadata.uid -or
                            $live.metadata.generation -ne $expected.metadata.generation -or
                            $live.spec.template.spec.containers[0].image -ne $expected.spec.template.spec.containers[0].image -or
                            $live.status.observedGeneration -ne $live.metadata.generation -or
                            $live.status.updatedReplicas -ne $live.spec.replicas -or
                            $live.status.availableReplicas -ne $live.spec.replicas) {
                            throw 'Deployment changed or replicas are unavailable'
                        }
                        Write-Host "Ready and available: $($live.status.availableReplicas) with $($live.spec.template.spec.containers[0].image)"
                    }

                    try {
                        Write-Host 'Checking the Jenkins AWS identity and EKS access'
                        $account = aws sts get-caller-identity --query Account --output text
                        if ($LASTEXITCODE -ne 0 -or $account -ne $env:AWS_ACCOUNT_ID) { throw 'Unexpected AWS account' }
                        aws eks update-kubeconfig --name $cluster --region $env:AWS_REGION --kubeconfig $env:KUBECONFIG
                        if ($LASTEXITCODE -ne 0) { throw 'Jenkins could not load the EKS cluster configuration' }
                        foreach ($verb in @('get','patch','list','watch')) {
                            kubectl auth can-i $verb deployments.apps -n $ns '--request-timeout=20s'
                            if ($LASTEXITCODE -ne 0) { throw "Jenkins lacks $verb on deployments in $ns or cannot connect" }
                        }
                        $digest = aws ecr describe-images --region $env:AWS_REGION --repository-name $env:ECR_REPOSITORY --image-ids "imageTag=$env:BUILD_NUMBER" --query 'imageDetails[0].imageDigest' --output text
                        if ($LASTEXITCODE -ne 0 -or $digest -notmatch '^sha256:[a-f0-9]{64}$') { throw 'Cannot resolve the published ECR tag' }
                        $target = "$repo@$digest"
                        $old = Read-ShopCart
                        $container = $old.spec.template.spec.containers[0]
                        if ($old.spec.paused -or $old.spec.replicas -lt 1 -or $container.name -ne 'shopcart' -or
                            $container.readinessProbe.httpGet.path -ne '/actuator/health/readiness') {
                            throw 'Expected an active ShopCart Deployment with its HTTP readiness probe'
                        }
                        Confirm-ShopCart $old
                        Write-Host "Build $env:BUILD_NUMBER deploying $target"
                        if ($container.image -ne $target) {
                            $null = Set-ShopCartImage $old $target 'server'
                            $new = Set-ShopCartImage $old $target 'none'
                            try {
                                Confirm-ShopCart $new
                            } catch {
                                $reason = $_.Exception.Message
                                Write-Warning "Release failed ($reason). Checking whether rollback is safe."
                                $live = Read-ShopCart
                                if ($live.metadata.uid -ne $old.metadata.uid -or $live.metadata.generation -ne $new.metadata.generation -or
                                    $live.spec.template.spec.containers[0].image -ne $target) {
                                    throw 'Live Deployment changed. Rollback skipped to protect the newer change.'
                                }
                                $restored = Set-ShopCartImage $live $container.image 'none'
                                Confirm-ShopCart $restored
                                throw "Release failed. Previous image restored and verified. $reason"
                            }
                        } else {
                            Write-Host 'This digest is already running and ready.'
                        }
                    } finally {
                        Remove-Item -LiteralPath $tmp -Recurse -Force
                    }
                '''
            }
        }

    }

    post {
        success {
            echo "Published ShopCart build ${env.BUILD_NUMBER}. EKS deployment is limited to feature/jenkins-pipeline."
        }
        failure {
            echo 'Pipeline failed. Check the failed stage and verify the live image before retrying.'
        }
        always {
            echo 'ShopCart pipeline finished.'
        }
    }
}

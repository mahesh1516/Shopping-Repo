pipeline {
    agent any

    options {
        skipDefaultCheckout(true)
        timestamps()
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
                checkout scm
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
                    --severity HIGH,CRITICAL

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
    }

    post {
        success {
            echo 'ShopCart CI Pipeline Completed Successfully'
            echo "Image pushed to ECR with tag ${env.BUILD_NUMBER}"
        }

        failure {
            echo 'Pipeline Failed. Check Console Output.'
        }

        always {
            echo 'Pipeline Execution Completed'
        }
    }
}
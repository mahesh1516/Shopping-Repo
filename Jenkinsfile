pipeline {
    agent any

    options {
        skipDefaultCheckout(true)
        timestamps()
    }

    environment {
        IMAGE_NAME = 'shopcart'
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
                bat 'mvn clean package'
            }
            post {
                always {
                    junit 'target/surefire-reports/*.xml'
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

        stage('Verify AWS Access') {
    steps {
        bat 'aws --version'
        bat 'aws sts get-caller-identity'
    }
}
    }

    post {
        success {
            echo 'ShopCart CI Pipeline Completed Successfully'
        }

        failure {
            echo 'Pipeline Failed. Check Console Output.'
        }

        always {
            echo 'Pipeline Execution Completed'
        }
    }
}
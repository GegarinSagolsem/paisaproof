// Declarative pipeline: unit tests -> integration tests (Testcontainers) -> image -> deploy.
// Needs an agent with JDK 21 and Docker. Deploy runs only on main.
pipeline {
    agent any
    options {
        timeout(time: 30, unit: 'MINUTES')
        disableConcurrentBuilds()
    }
    environment {
        IMAGE = "paisaproof:${env.BUILD_NUMBER}"
    }
    stages {
        stage('Unit tests') {
            steps { sh './mvnw -B test' }
            post { always { junit 'target/surefire-reports/*.xml' } }
        }
        stage('Integration tests') {
            steps { sh './mvnw -B verify -Dsurefire.skip=true' }
            post { always { junit allowEmptyResults: true, testResults: 'target/failsafe-reports/*.xml' } }
        }
        stage('Build image') {
            steps { sh 'docker build -t $IMAGE -t paisaproof:latest .' }
        }
        stage('Deploy to Kubernetes') {
            when { branch 'main' }
            steps {
                sh 'kubectl apply -f k8s/'
                sh 'kubectl -n paisaproof set image deployment/paisaproof app=$IMAGE'
                sh 'kubectl -n paisaproof rollout status deployment/paisaproof --timeout=180s'
            }
            post {
                failure { sh 'kubectl -n paisaproof rollout undo deployment/paisaproof || true' }
            }
        }
    }
}

// Declarative pipeline: unit tests -> integration tests (Testcontainers) -> image -> deploy to Kubernetes.
// Needs an agent with JDK 21, Docker and kubectl. Deploys only from main.
// Local run: see ci/jenkins/README.md (Jenkins in Docker, deploying to a kind cluster).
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
            // Unit tests already ran above; run only the *IT classes here.
            steps { sh './mvnw -B verify -Dtest=NONE -Dsurefire.failIfNoSpecifiedTests=false' }
            post { always { junit allowEmptyResults: true, testResults: 'target/failsafe-reports/*.xml' } }
        }
        stage('Build image') {
            steps { sh 'docker build -t $IMAGE .' }
        }
        stage('Deploy to Kubernetes') {
            // `branch` works in multibranch jobs; GIT_BRANCH covers a plain pipeline job.
            when {
                expression { env.BRANCH_NAME == 'main' || env.GIT_BRANCH == 'main' || env.GIT_BRANCH == 'origin/main' }
            }
            steps {
                // On a local kind cluster the image must be copied into the node; a real cluster pulls from a registry.
                sh 'if [ -n "$KIND_CLUSTER" ]; then kind load docker-image $IMAGE --name $KIND_CLUSTER; fi'
                sh 'kubectl apply -f k8s/'
                sh 'kubectl -n paisaproof set image deployment/paisaproof app=$IMAGE'
                sh 'kubectl -n paisaproof rollout status deployment/paisaproof --timeout=300s'
            }
            post {
                failure { sh 'kubectl -n paisaproof rollout undo deployment/paisaproof || true' }
            }
        }
    }
}

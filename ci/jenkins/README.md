# Running the Jenkins pipeline locally

Jenkins runs in Docker next to a [kind](https://kind.sigs.k8s.io/) Kubernetes cluster and runs `../../Jenkinsfile`:
unit tests, integration tests (Testcontainers, through the host's Docker), image build, and a rolling deploy to the cluster.

```bash
kind create cluster --name paisaproof
kind get kubeconfig --internal --name paisaproof > /tmp/kubeconfig-internal
docker build -t paisaproof-jenkins ci/jenkins

docker run -d --name paisaproof-jenkins --user root --network kind -p 127.0.0.1:8081:8080 \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -v "$PWD:/repo:ro" \
  -v /tmp/kubeconfig-internal:/root/.kube/config:ro \
  -e JAVA_OPTS="-Djenkins.install.runSetupWizard=false -Dhudson.plugins.git.GitSCM.ALLOW_LOCAL_CHECKOUT=true" \
  -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal -e KIND_CLUSTER=paisaproof \
  paisaproof-jenkins
docker exec paisaproof-jenkins git config --global --add safe.directory '*'
```

Then create a Pipeline job at http://localhost:8081 with "Pipeline script from SCM", Git URL `file:///repo`,
branch `*/main`, script path `Jenkinsfile`, and build it.

This setup is for a laptop only: security is off and Jenkins runs as root to reach the Docker socket,
so it is bound to 127.0.0.1. A shared Jenkins needs authentication, agents and a registry instead.

Result of the first run (Dec 2026): all 5 stages green, 66 tests reported (49 unit, 17 integration),
`paisaproof:1` rolled out to 2 replicas with zero restarts.

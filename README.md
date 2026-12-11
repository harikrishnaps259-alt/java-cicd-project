Java CI/CD Pipeline with GitHub Actions, SonarQube, GitHub Packages and AWS EC2

01 - Build and Test 02 - SonarQube Analysis 03 - Publish and Deploy

An end-to-end CI/CD pipeline for a Java 17 Maven application. A single git push to main automatically builds and tests the code, enforces a SonarQube Quality Gate, publishes the package to GitHub Packages, and deploys the application to an AWS EC2 instance running as a systemd service.

GitHub Push → Build & Unit Tests → SonarQube Quality Gate → GitHub Packages → AWS EC2 Deployment → Live Application
Table of Contents
Project Overview
Architecture
Technology Stack
Repository Structure
The Application
Pipeline Details
Prerequisites
Run the Application Locally
Setup Guide
GitHub Secrets and Permissions
Deployment Verification
Pipeline Validation Tests
Security Considerations
Troubleshooting
Screenshots
Future Improvements
Key Learnings
1. Project Overview

This project demonstrates a complete multi-workflow CI/CD design rather than a single large YAML file. It consists of three independent GitHub Actions workflows that run in sequence. Each downstream workflow starts only when the one before it succeeds, so a failure at any stage stops the chain.

#	Workflow	File	Purpose
1	CI: Build and Unit Tests	01-java-ci.yml	Verify structure, compile, run JUnit tests, package, upload the JAR
2	CI: SonarQube Analysis	02-sonarqube-ci.yml	Static analysis and Quality Gate enforcement
3	CD: Publish and Deploy	03-deployment-cd.yml	Publish to GitHub Packages and deploy to AWS EC2

Core rule: a failed pipeline stops the chain. If compilation or a unit test fails in Pipeline 1, neither SonarQube nor deployment runs.

2. Architecture
 Developer
     |
     v
 GitHub Repository  (push to main)
     |
     v
 PIPELINE 1: BUILD & TEST
   - Checkout
   - Verify Maven structure and required files
   - Set up Java 17
   - mvn clean compile
   - mvn test
   - mvn package
   - Upload JAR artifact (java-app-jar)
     |
     |  SUCCESS ONLY  (workflow_run event)
     v
 PIPELINE 2: SONARQUBE
   - Checkout the exact commit SHA from Pipeline 1
   - mvn clean verify + sonar scan
   - Wait for the Quality Gate result
   - Upload JAR artifact (java-app-jar)
     |
     |  SUCCESS ONLY  (workflow_run event)
     v
 PIPELINE 3: PUBLISH & DEPLOY
   - Download the JAR from the Pipeline 2 run
   - mvn deploy -> GitHub Packages
   - Copy JAR to EC2 over SSH
   - Restart the systemd service
   - Health check, roll back on failure
     |
     v
 APPLICATION LIVE  (http://<EC2_PUBLIC_IP>:8080)
How the workflows communicate
Chaining: the workflow_run event, filtered on the exact upstream workflow name, with a check that conclusion == 'success'.
File handoff: artifacts. Artifacts are scoped to a single workflow run, so Pipeline 3 explicitly downloads java-app-jar using Pipeline 2's run-id, a token, and the actions: read permission.
Commit consistency: every downstream workflow checks out github.event.workflow_run.head_sha, so all stages operate on the same commit.
3. Technology Stack
Technology	Purpose
Java 17	Application language and runtime
Maven	Build, dependency management, packaging
JUnit 5	Unit testing
JaCoCo	Code coverage reporting
Git and GitHub	Source control
GitHub Actions	CI/CD automation
SonarQube Cloud	Static code analysis and Quality Gate
GitHub Packages	Maven package registry
AWS EC2 (Amazon Linux 2023)	Deployment target
Linux and systemd	Service management on the server
4. Repository Structure
java-cicd-project/
├── .github/
│   └── workflows/
│       ├── 01-java-ci.yml
│       ├── 02-sonarqube-ci.yml
│       └── 03-deployment-cd.yml
├── src/
│   ├── main/java/com/example/App.java
│   └── test/java/com/example/AppTest.java
├── .gitignore
├── pom.xml
└── README.md

Java file names and directory paths are case-sensitive on Linux runners (AppTest.java is not apptest.java).

5. The Application

A small Java application with calculator logic (addition, subtraction, multiplication, division with divide-by-zero handling) and a lightweight HTTP server built on the JDK's com.sun.net.httpserver. The server listens on port 8080 and returns a plain-text message, which gives systemd a long-running process to manage and gives the pipeline something to health-check.

Item	Value
Group ID	com.example
Artifact ID	java-cicd-app
Version	1.0.0-SNAPSHOT
Java version	17
Port	8080

The version uses -SNAPSHOT because GitHub Packages rejects re-publishing the same release version (HTTP 409). Snapshot versions can be republished on every push.

The server start-up is isolated in App.startServer(int port), so unit tests can start it on a random free port instead of binding 8080.

6. Pipeline Details
Pipeline 1: Build and Unit Tests (01-java-ci.yml)

Triggers: push and pull_request on main and develop.

Step	Description
Checkout	actions/checkout@v4
Verify structure	Fails if pom.xml, App.java or AppTest.java is missing
Setup Java	actions/setup-java@v4, Temurin 17, Maven cache
Compile	mvn clean compile
Test	mvn test, which fails the workflow on any failing test
Package	mvn package
Upload	actions/upload-artifact@v4, artifact name java-app-jar
Pipeline 2: SonarQube Analysis (02-sonarqube-ci.yml)

Trigger: workflow_run of 01 - Java Build and Unit Tests (type completed).

Job condition: runs only if Pipeline 1's conclusion is success, the originating event was push, and the branch is main.

Step	Description
Checkout	The exact head_sha from Pipeline 1, with full history (fetch-depth: 0)
Setup Java	Temurin 17 with Maven cache
Scan	mvn clean verify with the Sonar Maven plugin and -Dsonar.qualitygate.wait=true
Upload	java-app-jar again, so Pipeline 3 can fetch it from this run

JaCoCo produces the coverage report during verify, which SonarQube reads to evaluate coverage conditions. A failed Quality Gate makes Maven fail, which fails Pipeline 2 and blocks deployment.

Pipeline 3: Publish and Deploy (03-deployment-cd.yml)

Trigger: workflow_run of 02 - SonarQube Analysis (type completed).

Job condition: Pipeline 2 conclusion is success and the branch is main.

Permissions: contents: read, actions: read, packages: write.

Step	Description
Checkout	Same commit SHA as the upstream runs
Setup Java	Configures Maven credentials for the github server ID
Download JAR	Cross-run artifact download using run-id and GITHUB_TOKEN
Publish	mvn deploy -DskipTests to GitHub Packages
Setup SSH	Writes the private key from secrets with chmod 600
Copy	scp the JAR to /tmp/app.jar on EC2
Deploy	Stop service, back up the old JAR, replace it, start the service
Verify	Retries curl http://localhost:8080 for up to 30 seconds
Roll back	If the health check fails, restores the previous JAR and fails the workflow

A concurrency group prevents two deployments from running against the server at the same time.

7. Prerequisites
GitHub account
Java 17 and Maven 3.8+ (for local builds)
A SonarQube Cloud account (a SonarQube server must be reachable from GitHub-hosted runners, so a server on a laptop will not work)
An AWS account with permission to launch EC2 instances
Git
8. Run the Application Locally
bash
git clone https://github.com/harikrishnaps259-alt/java-cicd-project.git
cd java-cicd-project

mvn clean compile        # compile
mvn test                 # run unit tests
mvn clean verify         # tests + coverage report + JAR

java -jar target/java-cicd-app-1.0.0-SNAPSHOT.jar

In a second terminal:

bash
curl http://localhost:8080
# Hello! Java CI/CD Application is Running Successfully!

On Windows PowerShell, use curl.exe instead of curl.

9. Setup Guide
9.1 SonarQube Cloud
Sign in at https://sonarcloud.io with GitHub and create an organization.
Import the java-cicd-project repository.
Under Administration → Analysis Method, turn Automatic Analysis off (analysis is run from GitHub Actions).
Generate a token under My Account → Security.
Set these properties in pom.xml:
xml
<sonar.organization>YOUR_ORG_KEY</sonar.organization>
<sonar.projectKey>YOUR_PROJECT_KEY</sonar.projectKey>

The default Sonar way Quality Gate requires coverage on new code, which is why JaCoCo is part of the build.

9.2 GitHub Packages

pom.xml contains:

xml
<distributionManagement>
    <repository>
        <id>github</id>
        <name>GitHub Packages</name>
        <url>https://maven.pkg.github.com/harikrishnaps259-alt/java-cicd-project</url>
    </repository>
</distributionManagement>

The repository <id> (github) must match the server-id configured in actions/setup-java in Pipeline 3. Authentication uses the built-in GITHUB_TOKEN with the packages: write permission. No personal access token is needed.

9.3 AWS EC2
Launch an Amazon Linux 2023 instance (free-tier eligible type) with a new key pair (.pem).
Security group inbound rules:
Type	Port	Source
SSH	22	See the security note below
Custom TCP	8080	Your IP (or as required)
Connect and install Java and create the application directory:
bash
sudo dnf update -y
sudo dnf install -y java-17-amazon-corretto-headless
sudo mkdir -p /opt/java-app
sudo chown ec2-user:ec2-user /opt/java-app
Create the systemd service:
bash
sudo tee /etc/systemd/system/java-app.service > /dev/null <<'EOF'
[Unit]
Description=Java Calculator Application
After=network.target

[Service]
User=ec2-user
WorkingDirectory=/opt/java-app
ExecStart=/usr/bin/java -jar /opt/java-app/app.jar
Restart=on-failure
RestartSec=5
SuccessExitStatus=143

[Install]
WantedBy=multi-user.target
EOF

sudo systemctl daemon-reload
sudo systemctl enable java-app

The service is started by Pipeline 3 after the first JAR is deployed.

10. GitHub Secrets and Permissions

Add under Settings → Secrets and variables → Actions → New repository secret:

Secret	Used by	Purpose
SONAR_HOST_URL	Pipeline 2	https://sonarcloud.io (or your SonarQube server URL)
SONAR_TOKEN	Pipeline 2	SonarQube authentication token
EC2_HOST	Pipeline 3	EC2 public IP or DNS name
EC2_USERNAME	Pipeline 3	SSH user (ec2-user on Amazon Linux)
EC2_SSH_KEY	Pipeline 3	Full contents of the private .pem key, including the BEGIN/END lines

GITHUB_TOKEN is provided automatically by GitHub Actions.

Workflow	Permissions
Pipeline 1	default (read)
Pipeline 2	contents: read, actions: read
Pipeline 3	contents: read, actions: read, packages: write

Never commit private keys, tokens or passwords. Add *.pem to .gitignore.

11. Deployment Verification

After a successful run of all three pipelines:

bash
# On the EC2 instance
sudo systemctl status java-app      # Active: active (running)
curl http://localhost:8080          # Hello! Java CI/CD Application is Running Successfully!

From a browser: http://<EC2_PUBLIC_IP>:8080 (use http, not https).

The published package appears in the repository's Packages section as com.example.java-cicd-app.

12. Pipeline Validation Tests

The pipeline was validated by deliberately breaking each stage:

Test scenario	Expected result
Remove App.java	Pipeline 1 fails
Remove pom.xml	Pipeline 1 fails
Remove AppTest.java	Pipeline 1 fails
Introduce a compilation error	Pipeline 1 fails
Introduce a failing unit test	Pipeline 1 fails, Pipelines 2 and 3 do not run
Fix build and test errors	Pipeline 1 succeeds
Remove tests so coverage drops below the gate	Pipeline 2 fails, Pipeline 3 does not run
Fix the quality issue	Pipeline 2 succeeds
Use incorrect EC2 SSH credentials	Pipeline 3 fails
Use valid credentials and a prepared server	Deployment proceeds
Complete a successful deployment	Application is accessible
13. Security Considerations
Trusted triggers only. Pipelines 2 and 3 run only for pushes to main, so code from pull requests never reaches the secrets or the server.
Least privilege. Each workflow declares only the permissions it needs.
No hardcoded credentials. All tokens and keys come from GitHub secrets. GITHUB_TOKEN is short-lived and scoped to the run.
Same-commit guarantee. Downstream workflows check out the upstream head_sha.
SSH exposure. GitHub-hosted runner IP addresses change, so restricting port 22 to a single address is not practical. For this lab, SSH may be opened broadly while relying on key-only authentication. This is not production-safe. Close or restrict the rule after testing, and consider a self-hosted runner or AWS Systems Manager for real environments.
Non-root service. The application runs as ec2-user, not root.
14. Troubleshooting
Symptom	Likely cause
Pipeline 2 or 3 never starts	The workflows: name does not exactly match the upstream workflow's name:, or the workflow file is not on main
Pipeline 2 or 3 starts but the job is skipped	The if condition did not match (not a push, not main, or upstream did not succeed)
"Conflicting analysis" error in SonarQube	Automatic Analysis is still enabled
SonarQube 401 / not authorized	Wrong or expired SONAR_TOKEN
Quality Gate fails on 0% coverage	JaCoCo is missing, or mvn verify was not used
Artifact download fails	Missing run-id, github-token or actions: read, or the upstream run did not upload java-app-jar
mvn deploy returns 401 / 403	Missing packages: write, or server-id does not match <id>github</id>
mvn deploy returns 409	Re-publishing a release version. Use -SNAPSHOT or bump the version
mvn deploy returns 422	The URL in distributionManagement does not match the owner/repository (use lowercase)
SSH Permission denied (publickey)	Wrong EC2_USERNAME, or the key was pasted without BEGIN/END lines
SSH connection timeout	Port 22 closed, or EC2_HOST changed after an instance restart
Service fails to start	Run sudo journalctl -u java-app -n 50 on the server
Browser cannot connect	Port 8080 not allowed in the security group, or https used instead of http
15. Screenshots

Add your own screenshots here.

Description	Image
Successful run of all three workflows	docs/screenshots/workflows-success.png
Failed run showing the chain stopping	docs/screenshots/pipeline-failure.png
SonarQube Quality Gate (Passed)	docs/screenshots/sonarqube-quality-gate.png
GitHub Packages publication	docs/screenshots/github-packages.png
EC2 systemctl status java-app	docs/screenshots/ec2-service-status.png
Application running in the browser	docs/screenshots/browser-output.png

Example embed:

markdown
![Quality Gate](docs/screenshots/sonarqube-quality-gate.png)

Do not include screenshots that expose tokens, private keys or your server's IP address.

16. Future Improvements
Replace open SSH with AWS Systems Manager or a self-hosted runner
Authenticate to AWS with GitHub OIDC instead of long-lived keys
Containerize with Docker and push to Amazon ECR
Add a staging environment and a manual approval gate before production
Provision the server with Terraform or CloudFormation
Add an HTTPS load balancer or reverse proxy (ALB or Nginx)
Add notifications (Slack or email) for failed pipelines
Add dependency scanning (Dependabot) and a container or vulnerability scan
17. Key Learnings
Designing multi-workflow pipelines with workflow_run, and why completed needs an explicit success check
Artifact handoff between separate workflow runs
Quality Gates as an enforced pass/fail check, beyond passing unit tests
Maven lifecycle and publishing to a package registry
Least-privilege permissions and secrets management in GitHub Actions
SSH-based deployment, systemd service management, health checks and rollback
Treating pipeline failure paths as something to test, not just the success path
Author

harikrishnaps259-alt GitHub: https://github.com/harikrishnaps259-alt

License

This project is for learning and portfolio purposes. Add a license of your choice (for example MIT) if you plan to share it publicly.

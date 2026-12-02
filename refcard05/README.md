# RefCard05 · Business Trips
Das Frontend verwendet die BBW-Vorlage auf v1-start. Beide Repos werden getrennt gebaut. In AWS bedient ein gemeinsamer Application Load Balancer die Oberfläche und die API. Der Browser ruft damit dieselbe Origin auf. nginx liefert das gebaute React-Frontend aus; Spring Boot liest und schreibt Reisedaten in MariaDB.

## Lokal starten
Beide Repos nebeneinander auschecken, das Frontend unter dem Verzeichnisnamen frontend. Alternativ FRONTEND_DIR auf seinen absoluten Pfad setzen. Im Backend-Verzeichnis refcard05 in Bash:

```bash
test -e .env || (umask 077; echo "DB_PASSWORD=$(openssl rand -hex 24)" >.env)
docker compose up --build -d
docker compose ps
curl --fail http://localhost:3000/v1/trips
```

Die App unter http://localhost:3000 öffnen. Lokal bleiben Daten und Mitarbeiterfotos in benannten Volumes. Mit `docker compose down` stoppen. Das DB-Passwort bei bestehendem DB-Volume beibehalten.

## AWS Academy
Beide Repos in CloudShell nebeneinander bereitstellen. Im Backend-Verzeichnis refcard05 `bash setup.sh` starten. Das Skript ergänzt den RefCard03-Aufbau um einen privaten S3-Bucket, das Frontend-ECR und einen zweiten Fargate-Service. Die bestehende Backend-Zielgruppe bedient /v1 und /actuator. Die Listener-Regel leitet die Oberfläche und ihre Assets zum Frontend. Das Setup setzt eine Default-VPC mit Subnetzen in zwei Availability Zones voraus.

In beiden GitHub-Repos die temporären AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY und AWS_SESSION_TOKEN unter Settings → Secrets and variables → Actions als Secrets setzen. Bei jeder neuen Lab-Session alle drei ersetzen. Im Produktionskonto kann GitHub per OIDC eine vertrauensgebundene Rolle kurzzeitig übernehmen. Im Lab laufen die Workflows mit den Sitzungsschlüsseln.

Repository-Variablen: In beiden DEPLOY_ECS=true und AWS_REGION=us-east-1 setzen. Backend: RDS_ENDPOINT, DB_SECRET_ARN, ALB_DNS aus dem Setup übernehmen. Frontend: VITE_API_BASE_URL aus dem Setup übernehmen. Backend-Variablen DEPLOY_EC2 und PUSH_DOCKERHUB können für RefCard05 deaktiviert bleiben. Die MariaDB-Verbindung erhält das Passwort beim Start aus Secrets Manager.

Zuerst das Backend deployen, anschliessend das Frontend. Ein Push auf main baut nach den Tests ein Image mit langem Commit-SHA. Ein Tag wie v1.2.0 erzeugt zusätzlich das ECR-Tag 1.2.0. ECS verwendet den Commit-SHA und wartet beim Rolling Deployment auf stabile Tasks.

## S3-Berechtigungen
Die ECS-Ausführungsrolle startet den Container. Die Task-Rolle stellt dem laufenden Backend die S3-Zugangsdaten bereit. In Academy verwendet die Task-Definition die vorhandene LabRole. Ihre effektiven Berechtigungen hängen vom Lab ab und können breiter sein. Für ein Konto mit IAM-Verwaltung beschreibt s3-task-policy.json die auf einen Bucket begrenzte Policy für eine dedizierte Backend-Task-Rolle; ACCOUNT und REGION ersetzen. Lokale Fotos aus RefCard04 müssen bei Übernahme bestehender Daten unter photos/ mit unverändertem Dateinamen in S3 kopiert werden.

## Nachweise für die Abgabe
Nach dem tatsächlichen Deploy je Repo Commit, grünen Workflow, Git-Tag und entsprechende ECR-Tags aufnehmen. In ECS beide Services mit laufenden Tasks und neuer Revision zeigen. Die App öffnen und /v1/trips aufrufen. Eine Mitarbeiter-ID über /v1/employees ermitteln, dann über POST /v1/employees/{id}/photo ein Bild im Multipart-Feld file hochladen. GET auf denselben Pfad prüfen und das Objekt unter photos/ im privaten Bucket zeigen. Den MariaDB-Status und die VPC-Anbindung in RDS dokumentieren. Screenshots erst nach erfolgreicher Prüfung ergänzen.

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export AWS_REGION="${AWS_REGION:-us-east-1}" AWS_PAGER=""
export AWS_DEFAULT_REGION="$AWS_REGION"
account=$(aws sts get-caller-identity --query Account --output text)
bucket="refcard05-photos-$account-$AWS_REGION"
if ! aws s3api head-bucket --bucket "$bucket" --expected-bucket-owner "$account" 2>/dev/null; then
    args=(--bucket "$bucket")
    if [[ $AWS_REGION != us-east-1 ]]; then
        args+=(--create-bucket-configuration "LocationConstraint=$AWS_REGION")
    fi
    aws s3api create-bucket "${args[@]}"
fi
aws s3api put-public-access-block --bucket "$bucket" --public-access-block-configuration 'BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true'
bash ../scripts/aws-ecs-setup.sh
app=biztrips-frontend
cluster=biztrips-backend-cluster
alb=$(aws elbv2 describe-load-balancers --names biztrips-backend-alb --query 'LoadBalancers[0]' --output json)
vpc=$(jq -r .VpcId <<<"$alb")
albsg=$(jq -r '.SecurityGroups[0]' <<<"$alb")
subnets=$(jq -r '[.AvailabilityZones[].SubnetId]|join(",")' <<<"$alb")
sg=$(aws ec2 describe-security-groups --filters "Name=vpc-id,Values=$vpc" "Name=group-name,Values=$app-sg" --query 'SecurityGroups[0].GroupId' --output text)
if [[ $sg == None ]]; then
    sg=$(aws ec2 create-security-group --vpc-id "$vpc" --group-name "$app-sg" --description 'Frontend port 80 from ALB' --query GroupId --output text)
fi
if [[ $(aws ec2 describe-security-group-rules --filters "Name=group-id,Values=$sg" --output json | jq --arg src "$albsg" '[.SecurityGroupRules[]|select(.FromPort==80 and .ReferencedGroupInfo.GroupId==$src)]|length') == 0 ]]; then
    aws ec2 authorize-security-group-ingress --group-id "$sg" --protocol tcp --port 80 --source-group "$albsg"
fi
aws ecr describe-repositories --repository-names "$app" >/dev/null 2>&1 || aws ecr create-repository --repository-name "$app"
if [[ $(aws logs describe-log-groups --log-group-name-prefix "/ecs/$app" --output json | jq --arg group "/ecs/$app" '[.logGroups[]|select(.logGroupName==$group)]|length') == 0 ]]; then
    aws logs create-log-group --log-group-name "/ecs/$app"
fi
tg=$(aws elbv2 describe-target-groups --names "$app-tg" --query 'TargetGroups[0].TargetGroupArn' --output text 2>/dev/null) || tg=$(aws elbv2 create-target-group --name "$app-tg" --protocol HTTP --port 80 --vpc-id "$vpc" --target-type ip --health-check-path / --query 'TargetGroups[0].TargetGroupArn' --output text)
listener=$(aws elbv2 describe-listeners --load-balancer-arn "$(jq -r .LoadBalancerArn <<<"$alb")" --query 'Listeners[?Port==`80`].ListenerArn|[0]' --output text)
rules=$(aws elbv2 describe-rules --listener-arn "$listener" --output json)
if ! jq -e --arg tg "$tg" '.Rules[]|select(.Actions[].TargetGroupArn==$tg)' <<<"$rules" >/dev/null; then
    aws elbv2 create-rule --listener-arn "$listener" --priority 105 --conditions 'Field=path-pattern,Values=/,/assets/*,/images/*,/favicon.ico,/vite.svg' --actions "Type=forward,TargetGroupArn=$tg"
fi
front="${FRONTEND_DIR:-../../frontend}"
rendered=$(mktemp)
trap 'rm -f "$rendered"' EXIT
sed -e "s/__AWS_ACCOUNT_ID__/$account/g" -e "s/__AWS_REGION__/$AWS_REGION/g" "$front/task-definition.json" > "$rendered"
revision=$(aws ecs register-task-definition --cli-input-json "file://$rendered" --query taskDefinition.taskDefinitionArn --output text)
if [[ $(aws ecs describe-services --cluster "$cluster" --services "$app-service" --query 'services[0].status' --output text) != ACTIVE ]]; then
    aws ecs create-service --cluster "$cluster" --service-name "$app-service" --task-definition "$revision" --desired-count 0 --launch-type FARGATE --network-configuration "awsvpcConfiguration={subnets=[$subnets],securityGroups=[$sg],assignPublicIp=ENABLED}" --load-balancers "targetGroupArn=$tg,containerName=$app,containerPort=80"
fi
echo "VITE_API_BASE_URL=http://$(jq -r .DNSName <<<"$alb")/"
echo "S3-Bucket: $bucket"

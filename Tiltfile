# Build: build the image with Buildpacks and load it straight into the minikube cluster
custom_build(
    ref = 'catalog-service',
    command = './gradlew bootBuildImage --imageName $EXPECTED_REF && minikube image load $EXPECTED_REF --profile polar',
    deps = ['build.gradle', 'src'],
    skips_local_docker = True
)

# Deploy
k8s_yaml(['k8s/deployment.yml', 'k8s/service.yml'])

# Manage
k8s_resource('catalog-service', port_forwards = ['9001'])

# Our cluster profile is not named "minikube", so allow it explicitly
allow_k8s_contexts('polar')

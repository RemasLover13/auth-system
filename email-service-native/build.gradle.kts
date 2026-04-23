plugins {
    id("java")
}

group = "com.remaslover"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.apache.kafka:kafka-clients:4.2.0")

    implementation("tools.jackson.core:jackson-databind:3.1.2")
    implementation("tools.jackson.datatype:jackson-datatype-jsr310:3.0.0-rc2")

    implementation("ch.qos.logback:logback-classic:1.5.32")
    implementation("org.slf4j:slf4j-api:2.0.17")

    compileOnly("org.projectlombok:lombok:1.18.46")
    annotationProcessor("org.projectlombok:lombok:1.18.46")

    implementation("commons-cli:commons-cli:1.11.0")
}

tasks.test {
    useJUnitPlatform()
}
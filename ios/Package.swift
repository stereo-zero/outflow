// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "Outflow",
    platforms: [
        .iOS(.v17),
        .macOS(.v14)
    ],
    products: [
        .library(name: "Outflow", targets: ["Outflow"]),
        .library(name: "OutflowCore", targets: ["OutflowCore"])
    ],
    targets: [
        .target(
            name: "OutflowCore",
            path: "Sources/OutflowCore"
        ),
        .target(
            name: "Outflow",
            dependencies: ["OutflowCore"],
            path: "Sources/Outflow",
            resources: [
                .copy("Resources/outflow_logo.png")
            ]
        ),
        .testTarget(
            name: "OutflowCoreTests",
            dependencies: ["OutflowCore"],
            path: "Tests/OutflowCoreTests"
        )
    ]
)

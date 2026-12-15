import SwiftUI
import OutflowCore

struct BarChartEntry: Identifiable {
    var id: String { label + "-\(index)" }
    let index: Int
    let label: String
    let valuePaise: Int64
    let isToday: Bool
    let detailText: String
}

// MARK: - Monthly Bar Chart (Tappable bars + Private Mode)

struct MonthlyBarChart: View {
    let entries: [BarChartEntry]
    var masked: Bool = false
    var onTapChart: (() -> Void)? = nil

    @Environment(\.outflowColors) private var colors
    @State private var selectedIndex: Int? = nil

    var body: some View {
        if masked {
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(colors.backgroundSecondary)
                .frame(height: 164)
                .overlay(
                    Text("Amounts hidden")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(colors.inkMuted)
                )
        } else if entries.isEmpty {
            Text("No spending recorded yet")
                .font(.system(size: 13))
                .foregroundStyle(colors.inkMuted)
                .frame(maxWidth: .infinity, minHeight: 140)
        } else {
            let maxVal = max(entries.map(\.valuePaise).max() ?? 1, 1)
            VStack(alignment: .leading, spacing: 8) {
                if let idx = selectedIndex, idx < entries.count {
                    Text("\(entries[idx].label): \(entries[idx].detailText)")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(colors.accentPrimary)
                }

                HStack(alignment: .bottom, spacing: 5) {
                    ForEach(entries) { entry in
                        let ratio = CGFloat(entry.valuePaise) / CGFloat(maxVal)
                        let height = entry.valuePaise > 0 ? max(8, ratio * 124) : 4
                        let highlighted = selectedIndex == entry.index || (selectedIndex == nil && entry.isToday)
                        VStack(spacing: 4) {
                            Spacer(minLength: 0)
                            RoundedRectangle(cornerRadius: 6, style: .continuous)
                                .fill(
                                    entry.valuePaise <= 0
                                        ? AnyShapeStyle(colors.divider)
                                        : AnyShapeStyle(LinearGradient(
                                            colors: highlighted
                                                ? [colors.accentSecondary, colors.accentDeep]
                                                : [colors.accentPrimary.opacity(0.85), colors.accentPrimary.opacity(0.42)],
                                            startPoint: .top,
                                            endPoint: .bottom
                                        ))
                                )
                                .frame(height: height)
                                .animation(.spring(response: 0.45, dampingFraction: 0.8), value: entry.valuePaise)
                        }
                        .frame(maxWidth: .infinity)
                        .contentShape(Rectangle())
                        .onTapGesture {
                            OutflowHaptics.selection()
                            selectedIndex = selectedIndex == entry.index ? nil : entry.index
                            if selectedIndex == nil { onTapChart?() }
                        }
                    }
                }
                .frame(height: 130)
                .overlay(alignment: .bottom) {
                    Rectangle().fill(colors.divider).frame(height: 1)
                }

                HStack {
                    let step = max(1, entries.count / 5)
                    ForEach(entries) { entry in
                        if entry.index % step == 0 || entry.index == entries.count - 1 {
                            Text(entry.label)
                                .font(.system(size: 10, weight: .medium))
                                .foregroundStyle(selectedIndex == entry.index ? colors.accentPrimary : colors.inkMuted)
                            if entry.index != entries.count - 1 { Spacer(minLength: 0) }
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Interactive Animated OutflowCategory Donut Chart

struct CategoryDonutChart: View {
    let slices: [CategorySlice]
    let totalFormatted: String
    var masked: Bool = false
    @Binding var selectedSliceId: String?
    var onOpenSlice: ((String) -> Void)? = nil

    @Environment(\.outflowColors) private var colors
    @State private var sweepProgress: CGFloat = 0

    var body: some View {
        if masked {
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(colors.backgroundSecondary)
                .frame(height: 210)
                .overlay(Text("Amounts hidden").font(.system(size: 13)).foregroundStyle(colors.inkMuted))
        } else if slices.isEmpty {
            Text("No category data for this period")
                .font(.system(size: 13))
                .foregroundStyle(colors.inkMuted)
                .frame(maxWidth: .infinity, minHeight: 160)
        } else {
            let total = max(1, slices.reduce(0) { $0 + $1.amountPaise })
            let selected = slices.first { $0.categoryId == selectedSliceId }

            VStack(spacing: 16) {
                ZStack {
                    Canvas { ctx, size in
                        let center = CGPoint(x: size.width / 2, y: size.height / 2)
                        let radius = min(size.width, size.height) / 2 - 18
                        var startAngle: Double = -90

                        for slice in slices {
                            let fraction = Double(slice.amountPaise) / Double(total)
                            let sweep = fraction * 360.0 * Double(sweepProgress)
                            let isSelected = slice.categoryId == selectedSliceId
                            let isDimmed = selectedSliceId != nil && !isSelected

                            var path = Path()
                            path.addArc(
                                center: center,
                                radius: isSelected ? radius + 5 : radius,
                                startAngle: .degrees(startAngle + 1.2),
                                endAngle: .degrees(startAngle + max(1.5, sweep - 1.2)),
                                clockwise: false
                            )
                            ctx.stroke(
                                path,
                                with: .color(Color(hex: slice.colorHex).opacity(isDimmed ? 0.30 : 1.0)),
                                style: StrokeStyle(lineWidth: isSelected ? 26 : 20, lineCap: .round)
                            )
                            startAngle += sweep
                        }
                    }
                    .frame(width: 210, height: 210)
                    .drawingGroup()
                    .gesture(
                        SpatialTapGesture().onEnded { value in
                            let center = CGPoint(x: 105, y: 105)
                            let dx = value.location.x - center.x
                            let dy = value.location.y - center.y
                            let dist = hypot(dx, dy)
                            guard dist >= 55 && dist <= 115 else {
                                selectedSliceId = nil
                                return
                            }
                            var angle = atan2(dy, dx) * 180 / .pi + 90
                            if angle < 0 { angle += 360 }
                            var accum: Double = 0
                            for slice in slices {
                                let sweep = (Double(slice.amountPaise) / Double(total)) * 360.0
                                if angle >= accum && angle <= accum + sweep {
                                    OutflowHaptics.selection()
                                    withAnimation(.spring(response: 0.32, dampingFraction: 0.78)) {
                                        selectedSliceId = selectedSliceId == slice.categoryId ? nil : slice.categoryId
                                    }
                                    break
                                }
                                accum += sweep
                            }
                        }
                    )

                    // Center readout
                    VStack(spacing: 3) {
                        Text(selected?.categoryName ?? "Total spent")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundStyle(colors.inkMuted)
                            .lineLimit(1)
                        Text(selected.map { IndianRupeeFormatter.formatPaise($0.amountPaise) } ?? totalFormatted)
                            .font(.system(size: 20, weight: .bold).monospacedDigit())
                            .foregroundStyle(colors.inkPrimary)
                        if let sel = selected {
                            Text("\(Int(sel.percentage.rounded()))% · Tap below")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(Color(hex: sel.colorHex))
                        }
                    }
                    .frame(width: 126)
                }

                // Interactive category legend rows
                VStack(spacing: 8) {
                    ForEach(slices.prefix(6)) { slice in
                        let isSelected = slice.categoryId == selectedSliceId
                        Button {
                            OutflowHaptics.selection()
                            if isSelected {
                                onOpenSlice?(slice.categoryId)
                            } else {
                                withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) {
                                    selectedSliceId = slice.categoryId
                                }
                            }
                        } label: {
                            HStack(spacing: 10) {
                                Circle()
                                    .fill(Color(hex: slice.colorHex))
                                    .frame(width: 10, height: 10)
                                Text(slice.categoryName)
                                    .font(.system(size: 14, weight: isSelected ? .bold : .medium))
                                    .foregroundStyle(colors.inkPrimary)
                                Spacer()
                                Text("\(Int(slice.percentage.rounded()))%")
                                    .font(.system(size: 12, weight: .medium))
                                    .foregroundStyle(colors.inkMuted)
                                Text(IndianRupeeFormatter.formatPaise(slice.amountPaise))
                                    .font(.system(size: 14, weight: .semibold).monospacedDigit())
                                    .foregroundStyle(colors.inkPrimary)
                            }
                            .padding(.horizontal, 10)
                            .padding(.vertical, 8)
                            .background(isSelected ? Color(hex: slice.colorHex).opacity(0.12) : Color.clear)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .onAppear {
                withAnimation(.easeOut(duration: 0.7)) { sweepProgress = 1.0 }
            }
        }
    }
}

// MARK: - Draggable Spending Trend Area Chart

struct SpendingTrendChart: View {
    let points: [DailySpendPoint]
    var masked: Bool = false

    @Environment(\.outflowColors) private var colors
    @State private var dragIndex: Int? = nil

    var body: some View {
        if masked {
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(colors.backgroundSecondary)
                .frame(height: 170)
                .overlay(Text("Amounts hidden").font(.system(size: 13)).foregroundStyle(colors.inkMuted))
        } else if points.count < 2 {
            Text("Add more days of data to see trend")
                .font(.system(size: 13))
                .foregroundStyle(colors.inkMuted)
                .frame(maxWidth: .infinity, minHeight: 140)
        } else {
            let maxVal = max(points.map(\.expensePaise).max() ?? 1, 1)

            VStack(alignment: .leading, spacing: 8) {
                if let idx = dragIndex, idx < points.count {
                    let pt = points[idx]
                    HStack {
                        Text(OutflowFormatters.dayMonth.string(from: pt.date.toDate()))
                            .font(.system(size: 12, weight: .medium))
                            .foregroundStyle(colors.inkMuted)
                        Text(IndianRupeeFormatter.formatPaise(pt.expensePaise))
                            .font(.system(size: 13, weight: .bold).monospacedDigit())
                            .foregroundStyle(colors.accentPrimary)
                    }
                } else {
                    Text("Drag along curve to inspect daily spend")
                        .font(.system(size: 11))
                        .foregroundStyle(colors.inkMuted)
                }

                GeometryReader { geo in
                    let w = geo.size.width
                    let h = geo.size.height
                    let coords: [CGPoint] = points.enumerated().map { idx, pt in
                        let x = w * CGFloat(idx) / CGFloat(max(1, points.count - 1))
                        let y = h - (CGFloat(pt.expensePaise) / CGFloat(maxVal)) * (h - 18) - 6
                        return CGPoint(x: x, y: y)
                    }

                    ZStack {
                        // Area fill
                        Path { path in
                            guard let first = coords.first else { return }
                            path.move(to: CGPoint(x: first.x, y: h))
                            path.addLine(to: first)
                            for i in 1..<coords.count {
                                let prev = coords[i - 1]
                                let cur = coords[i]
                                let midX = (prev.x + cur.x) / 2
                                path.addCurve(to: cur, control1: CGPoint(x: midX, y: prev.y), control2: CGPoint(x: midX, y: cur.y))
                            }
                            if let last = coords.last {
                                path.addLine(to: CGPoint(x: last.x, y: h))
                            }
                            path.closeSubpath()
                        }
                        .fill(
                            LinearGradient(
                                colors: [colors.accentPrimary.opacity(0.30), colors.accentPrimary.opacity(0.0)],
                                startPoint: .top,
                                endPoint: .bottom
                            )
                        )

                        // Smooth curve stroke
                        Path { path in
                            guard let first = coords.first else { return }
                            path.move(to: first)
                            for i in 1..<coords.count {
                                let prev = coords[i - 1]
                                let cur = coords[i]
                                let midX = (prev.x + cur.x) / 2
                                path.addCurve(to: cur, control1: CGPoint(x: midX, y: prev.y), control2: CGPoint(x: midX, y: cur.y))
                            }
                        }
                        .stroke(colors.accentPrimary, style: StrokeStyle(lineWidth: 2.8, lineCap: .round, lineJoin: .round))

                        // Draggable pointer line & glowing dot
                        if let idx = dragIndex, idx < coords.count {
                            let pt = coords[idx]
                            Path { p in
                                p.move(to: CGPoint(x: pt.x, y: 0))
                                p.addLine(to: CGPoint(x: pt.x, y: h))
                            }
                            .stroke(colors.accentPrimary.opacity(0.45), style: StrokeStyle(lineWidth: 1.5, dash: [4, 4]))

                            Circle()
                                .fill(colors.accentPrimary.opacity(0.25))
                                .frame(width: 22, height: 22)
                                .position(pt)
                            Circle()
                                .fill(colors.accentPrimary)
                                .frame(width: 10, height: 10)
                                .overlay(Circle().stroke(Color.white, lineWidth: 2))
                                .position(pt)
                        }
                    }
                    .contentShape(Rectangle())
                    .gesture(
                        DragGesture(minimumDistance: 0)
                            .onChanged { value in
                                let step = w / CGFloat(max(1, points.count - 1))
                                let idx = Int((value.location.x / step).rounded())
                                let clamped = max(0, min(points.count - 1, idx))
                                if dragIndex != clamped {
                                    OutflowHaptics.selection()
                                    dragIndex = clamped
                                }
                            }
                            .onEnded { _ in
                                withAnimation(.easeOut(duration: 0.2)) { dragIndex = nil }
                            }
                    )
                }
                .frame(height: 150)
            }
        }
    }
}

// MARK: - Spending Heatmap & Budget Progress Ring

struct SpendingHeatmap: View {
    let days: [HeatmapDay]
    var masked: Bool = false
    @Binding var selectedDay: HeatmapDay?
    @Environment(\.outflowColors) private var colors

    private let columns = Array(repeating: GridItem(.flexible(), spacing: 6), count: 7)
    private let weekdays = ["M", "T", "W", "T", "F", "S", "S"]

    var body: some View {
        if masked {
            Text("Amounts hidden")
                .font(.system(size: 13))
                .foregroundStyle(colors.inkMuted)
                .frame(maxWidth: .infinity, minHeight: 110)
        } else {
            VStack(spacing: 6) {
                HStack(spacing: 6) {
                    ForEach(Array(weekdays.enumerated()), id: \.offset) { _, w in
                        Text(w)
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(colors.inkMuted)
                            .frame(maxWidth: .infinity)
                    }
                }
                LazyVGrid(columns: columns, spacing: 6) {
                    ForEach(days) { day in
                        let alpha: Double = [0.08, 0.25, 0.48, 0.72, 1.0][max(0, min(4, day.intensityLevel))]
                        let isSelected = selectedDay?.date == day.date
                        Button {
                            OutflowHaptics.selection()
                            selectedDay = isSelected ? nil : day
                        } label: {
                            RoundedRectangle(cornerRadius: 8, style: .continuous)
                                .fill(day.intensityLevel == 0 ? colors.backgroundSecondary : colors.accentPrimary.opacity(alpha))
                                .frame(height: 32)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                                        .stroke(isSelected ? colors.accentPrimary : Color.clear, lineWidth: 2)
                                )
                                .overlay(
                                    Text("\(day.date.day)")
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundStyle(day.intensityLevel >= 3 ? Color.white : colors.inkSecondary)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }
}

struct BudgetProgressRing: View {
    let progress: Double
    let isOverBudget: Bool
    var size: CGFloat = 148
    @Environment(\.outflowColors) private var colors

    var body: some View {
        let clamped = max(0, min(1, progress))
        let ringColor = isOverBudget ? colors.expense : (progress > 0.85 ? colors.warning : colors.accentPrimary)
        ZStack {
            Circle()
                .stroke(colors.divider, lineWidth: 14)
            Circle()
                .trim(from: 0, to: clamped)
                .stroke(ringColor, style: StrokeStyle(lineWidth: 14, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .animation(.spring(response: 0.6, dampingFraction: 0.8), value: clamped)
        }
        .frame(width: size, height: size)
    }
}

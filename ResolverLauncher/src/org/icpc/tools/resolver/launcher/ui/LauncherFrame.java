package org.icpc.tools.resolver.launcher.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultCellEditor;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.TitledBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

import org.icpc.tools.contest.model.ContestUtil;
import org.icpc.tools.contest.model.IOrganization;
import org.icpc.tools.contest.model.IStanding;
import org.icpc.tools.contest.model.ITeam;
import org.icpc.tools.contest.model.internal.Contest;
import org.icpc.tools.resolver.launcher.AwardGenerator.Award;
import org.icpc.tools.resolver.launcher.ContestTimes;
import org.icpc.tools.resolver.launcher.FeedAwards;
import org.icpc.tools.resolver.launcher.Launcher;
import org.icpc.tools.resolver.launcher.OjData;
import org.icpc.tools.resolver.launcher.PackageWriter;
import org.icpc.tools.resolver.launcher.Settings;
import org.icpc.tools.resolver.launcher.Settings.AwardStyle;
import org.icpc.tools.resolver.launcher.Settings.Handling;
import org.icpc.tools.resolver.launcher.Settings.InputMode;
import org.icpc.tools.resolver.launcher.Settings.QuotaMode;
import org.icpc.tools.resolver.launcher.Verifier;

import com.formdev.flatlaf.themes.FlatMacLightLaf;

/**
 * The launcher window: pick the contest data, set the awards and resolver options, then generate
 * the contest package and start the resolver.
 */
public class LauncherFrame extends JFrame {
	private static final long serialVersionUID = 1L;

	// data
	private final JRadioButton csvMode = new JRadioButton("CSV 两件套（OJ 导出）");
	private final JRadioButton feedMode = new JRadioButton("现成的 event feed");
	private final JTextField submissionsField = new JTextField(36);
	private final JTextField standingsField = new JTextField(36);
	private final JTextField feedField = new JTextField(36);
	private final JTextField outputField = new JTextField(36);
	private final JLabel dataInfo = new JLabel(" ");
	private final JLabel timeHint = new JLabel(" ");
	private final JButton estimateButton = new JButton("按数据估计");
	private final JTextField contestName = new JTextField(20);
	private final JTextField startField = new JTextField(16);
	private final JSpinner durationSpin = intSpinner(0, 0, 100000);
	private final JSpinner freezeSpin = intSpinner(60, 0, 100000);
	private final JSpinner penaltySpin = intSpinner(20, 0, 1000);
	private final DefaultTableModel categoryModel = new DefaultTableModel(new Object[] { "类别（note 列）", "人数", "处理方式" },
			0) {
		private static final long serialVersionUID = 1L;

		@Override
		public boolean isCellEditable(int row, int col) {
			return col == 2;
		}
	};
	private final JTable categoryTable = new JTable(categoryModel);

	// awards
	private final JComboBox<AwardStyle> styleCombo = new JComboBox<>(AwardStyle.values());
	private final JTextField[] tierFields = { new JTextField(8), new JTextField(8), new JTextField(8) };
	private final JComboBox<QuotaMode> quotaCombo = new JComboBox<>(QuotaMode.values());
	private final JSpinner[] quotaSpins = { doubleSpinner(10), doubleSpinner(20), doubleSpinner(30) };
	private final JCheckBox ftsCheck = new JCheckBox("一血（每题第一个通过的评奖选手）");
	private final JCheckBox championCheck = new JCheckBox("第一名单独展示，文字：");
	private final JTextField championField = new JTextField(10);
	private final JTextField awardLogoField = new JTextField(28);
	private final JTextField starLogoField = new JTextField(28);

	// resolver
	private final JSpinner singleStepSpin = intSpinner(10, 0, 100000);
	private final JSpinner speedSpin = new JSpinner(new SpinnerNumberModel(1.0, 0.1, 20.0, 0.5));
	private final JSpinner advanceLineSpin = intSpinner(0, 0, 100000);
	private final JCheckBox awardLinesCheck = new JCheckBox("在各奖项分界处划线（第一、二、三档分别为金、银、铜色）");
	private final JComboBox<String> displayCombo = new JComboBox<>();
	private final JComboBox<String> fontCombo = new JComboBox<>();
	private final JTextField displayNameField = new JTextField(24);
	private final JSpinner rowOffsetSpin = intSpinner(4, 0, 50);
	private final JSpinner pauseSpin = intSpinner(0, 0, 100000);
	private final JCheckBox lightCheck = new JCheckBox("白底");
	private final JCheckBox testCheck = new JCheckBox("测试模式（忽略未评测的提交）");
	private final JCheckBox infoCheck = new JCheckBox("显示主持人信息（会剧透）");
	private final JTextField resolverDirField = new JTextField(28);

	// bottom
	private final JTextArea commandArea = new JTextArea(4, 60);
	private final JTextArea logArea = new JTextArea(6, 60);
	private final JButton runButton = new JButton("生成并滚榜");
	private final JButton stopButton = new JButton("停止滚榜");
	private final JButton previewButton = new JButton("预览结果…");

	private OjData data;
	private ContestTimes estimate;
	/** The CSV pair the start time and length were set for (new data gets a fresh estimate). */
	private String timesForCsv = "";
	private Process process;
	private boolean loading;

	public static void open() {
		FlatMacLightLaf.setup();
		SwingUtilities.invokeLater(() -> {
			LauncherFrame f = new LauncherFrame();
			f.setVisible(true);
		});
	}

	public LauncherFrame() {
		super("ICPC 滚榜启动器");
		setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab("比赛数据", wrap(buildDataTab()));
		tabs.addTab("奖项与图标", wrap(buildAwardsTab()));
		tabs.addTab("滚榜参数", wrap(buildResolverTab()));

		commandArea.setEditable(false);
		commandArea.setLineWrap(true);
		commandArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
		logArea.setEditable(false);
		logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

		JPanel bottom = new JPanel(new BorderLayout(0, 6));
		JScrollPane cmd = new JScrollPane(commandArea);
		cmd.setBorder(new TitledBorder("命令预览"));
		JScrollPane log = new JScrollPane(logArea);
		log.setBorder(new TitledBorder("运行日志"));
		JPanel texts = new JPanel(new BorderLayout(0, 6));
		texts.add(cmd, BorderLayout.NORTH);
		texts.add(log, BorderLayout.CENTER);
		bottom.add(texts, BorderLayout.CENTER);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
		JButton loadConfig = new JButton("读取配置…");
		JButton saveConfig = new JButton("保存配置…");
		buttons.add(loadConfig);
		buttons.add(saveConfig);
		buttons.add(previewButton);
		buttons.add(stopButton);
		buttons.add(runButton);
		bottom.add(buttons, BorderLayout.SOUTH);
		stopButton.setEnabled(false);
		getRootPane().setDefaultButton(runButton);

		JPanel root = new JPanel(new BorderLayout(0, 8));
		root.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		root.add(tabs, BorderLayout.CENTER);
		root.add(bottom, BorderLayout.SOUTH);
		setContentPane(root);

		loadConfig.addActionListener(e -> loadConfig());
		saveConfig.addActionListener(e -> saveConfig());
		previewButton.addActionListener(e -> preview());
		runButton.addActionListener(e -> run());
		stopButton.addActionListener(e -> stop());
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosed(WindowEvent e) {
				saveLast();
			}
		});

		Settings s = new Settings();
		File last = Settings.getDefaultFile();
		if (last.isFile()) {
			try {
				s = Settings.load(last);
			} catch (Exception e) {
				log("读取上次的设置失败: " + e.getMessage());
			}
		}
		apply(s);
		watch(root);
		reloadCsv();
		updatePreview();

		pack();
		setMinimumSize(new Dimension(820, 640));
		setLocationRelativeTo(null);
	}

	// ---------------------------------------------------------------- layout

	private JPanel buildDataTab() {
		ButtonGroup g = new ButtonGroup();
		g.add(csvMode);
		g.add(feedMode);
		csvMode.addActionListener(e -> updateModeEnabled());
		feedMode.addActionListener(e -> updateModeEnabled());

		Form input = new Form("数据来源");
		input.row(row(csvMode, feedMode));
		input.row("提交记录", fileRow(submissionsField, "csv", true));
		input.row("官方榜单", fileRow(standingsField, "csv", true));
		input.row("event feed", fileRow(feedField, "json", false));
		input.row("输出文件夹", dirRow(outputField, "留空则放在数据旁的 resolver-output"));
		input.row("", dataInfo);

		Form contest = new Form("比赛信息（CSV 中没有，根据数据预填，请核对）");
		contest.row("比赛名称", contestName);
		contest.row("开始时间", row(startField, new JLabel("格式 2025-12-14 13:00:00"), estimateButton));
		contest.row("时长（分钟）", row(durationSpin, new JLabel("封榜（分钟）"), freezeSpin, new JLabel("每次错误罚时（分钟）"),
				penaltySpin));
		contest.row("", timeHint);
		estimateButton.addActionListener(e -> applyEstimate());

		categoryTable.setRowHeight(26);
		categoryTable.getColumnModel().getColumn(2).setCellEditor(new DefaultCellEditor(new JComboBox<>(Handling.values())));
		categoryTable.setPreferredScrollableViewportSize(new Dimension(500, 100));
		JScrollPane tableScroll = new JScrollPane(categoryTable);
		JPanel cat = new JPanel(new BorderLayout(0, 4));
		cat.setBorder(new TitledBorder("选手类别"));
		cat.add(new JLabel("评奖：参与评奖，显示校徽；打星：显示但不评奖、名次显示 *，显示星星；不显示：不出现在滚榜中"),
				BorderLayout.NORTH);
		cat.add(tableScroll, BorderLayout.CENTER);

		return stack(input, contest, cat);
	}

	private JPanel buildAwardsTab() {
		styleCombo.addActionListener(e -> {
			if (loading)
				return;
			AwardStyle st = (AwardStyle) styleCombo.getSelectedItem();
			for (int i = 0; i < 3; i++)
				tierFields[i].setText(st.defaultNames[i]);
		});

		Form tiers = new Form("奖项");
		tiers.row("奖项类型", row(styleCombo, new JLabel("切换类型会把各档名称改回默认值")));
		tiers.row("各档名称", row(tierFields[0], tierFields[1], tierFields[2]));
		tiers.row("名额", row(quotaCombo, quotaSpins[0], quotaSpins[1], quotaSpins[2]));
		tiers.row("", new JLabel("按比例时，基数是“评奖”类别中至少通过 1 题的人数，各档向上取整；卡在分界线上完全同分的都给高一档"));
		tiers.row("", ftsCheck);
		tiers.row("", row(championCheck, championField));

		Form logos = new Form("图标（留空用内置图标）");
		logos.row("评奖选手", row(fileRow(awardLogoField, "png", false), new JLabel("内置：北京交通大学校徽")));
		logos.row("打星选手", row(fileRow(starLogoField, "png", false), new JLabel("内置：金色星星")));
		logos.row("", new JLabel("支持 png、svg、jpg"));

		return stack(tiers, logos);
	}

	private JPanel buildResolverTab() {
		GraphicsDevice[] devices = GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices();
		GraphicsDevice primary = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
		List<GraphicsDevice> ordered = new ArrayList<>();
		ordered.add(primary);
		for (GraphicsDevice d : devices)
			if (d != primary)
				ordered.add(d);
		for (int i = 0; i < ordered.size(); i++) {
			java.awt.Rectangle b = ordered.get(i).getDefaultConfiguration().getBounds();
			displayCombo.addItem((i + 1) + "：" + (i == 0 ? "主屏幕 " : "屏幕 ") + b.width + "×" + b.height);
		}
		for (int i = ordered.size(); i < 4; i++)
			displayCombo.addItem((i + 1) + "：（未连接）");

		fontCombo.setEditable(true);
		for (String f : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames())
			fontCombo.addItem(f);

		Form flow = new Form("滚榜节奏");
		flow.row("手动起始名次", row(singleStepSpin, new JLabel("从这一名往上每一步都要按键；0 = 关闭")));
		flow.row("速度", row(speedSpin, new JLabel("倍数，2 = 两倍快；滚榜时也可按 + / - 调整")));
		flow.row("从第几次停顿开始", row(pauseSpin, new JLabel("0 = 从头开始；彩排时用来跳到后面")));
		flow.row("", testCheck);

		Form look = new Form("画面");
		look.row("显示在", row(displayCombo, new JLabel("接投影时选第 2 块屏幕")));
		look.row("字体", fontCombo);
		look.row("队名格式", row(displayNameField, new JLabel("可用 {team.name} {org.name} {org.formal_name}")));
		look.row("奖项分界线", awardLinesCheck);
		look.row("自定义分界线", row(advanceLineSpin, new JLabel("在第几名下面再画一条黄线；0 = 不画")));
		look.row("", new JLabel("分界线的名次只数正式选手，打星选手不计入"));
		look.row("名次行上移", row(rowOffsetSpin, new JLabel("行，获奖者站在台上挡住屏幕下方时调大（默认 4）")));
		look.row("", row(lightCheck, infoCheck));

		Form install = new Form("Resolver 位置");
		install.row("Resolver 文件夹", dirRow(resolverDirField, "留空自动查找（与启动器同一个文件夹）"));

		return stack(flow, look, install);
	}

	// ---------------------------------------------------------------- settings <-> UI

	private void apply(Settings s) {
		loading = true;
		csvMode.setSelected(s.inputMode == InputMode.CSV);
		feedMode.setSelected(s.inputMode == InputMode.FEED);
		submissionsField.setText(s.submissionsCsv);
		standingsField.setText(s.standingsCsv);
		feedField.setText(s.feedFile);
		outputField.setText(s.outputDir);
		contestName.setText(s.contestName);
		startField.setText(s.startTime);
		durationSpin.setValue(s.durationMin);
		freezeSpin.setValue(s.freezeMin);
		penaltySpin.setValue(s.penaltyMin);
		savedCategories = new HashMap<>(s.categories);
		timesForCsv = s.timesForCsv;

		styleCombo.setSelectedItem(s.awardStyle);
		for (int i = 0; i < 3; i++) {
			tierFields[i].setText(s.tierNames[i]);
			quotaSpins[i].setValue(s.quotas[i]);
		}
		quotaCombo.setSelectedItem(s.quotaMode);
		ftsCheck.setSelected(s.firstToSolve);
		championCheck.setSelected(s.champion);
		championField.setText(s.championCitation);
		awardLogoField.setText(s.awardLogo);
		starLogoField.setText(s.starLogo);

		singleStepSpin.setValue(s.singleStep);
		speedSpin.setValue(s.speed);
		advanceLineSpin.setValue(s.advanceLine);
		awardLinesCheck.setSelected(s.awardLines);
		displayCombo.setSelectedIndex(Math.max(0, Math.min(displayCombo.getItemCount() - 1, s.display - 1)));
		fontCombo.setSelectedItem(s.font);
		displayNameField.setText(s.displayName);
		rowOffsetSpin.setValue(s.rowDisplayOffset);
		pauseSpin.setValue(s.pause);
		lightCheck.setSelected(s.light);
		testCheck.setSelected(s.test);
		infoCheck.setSelected(s.info);
		resolverDirField.setText(s.resolverDir);
		loading = false;
		updateModeEnabled();
	}

	private Map<String, Handling> savedCategories = new HashMap<>();

	private Settings collect() {
		Settings s = new Settings();
		s.inputMode = feedMode.isSelected() ? InputMode.FEED : InputMode.CSV;
		s.submissionsCsv = submissionsField.getText().trim();
		s.standingsCsv = standingsField.getText().trim();
		s.feedFile = feedField.getText().trim();
		s.outputDir = outputField.getText().trim();
		s.contestName = contestName.getText().trim();
		s.startTime = startField.getText().trim();
		s.durationMin = (Integer) durationSpin.getValue();
		s.freezeMin = (Integer) freezeSpin.getValue();
		s.penaltyMin = (Integer) penaltySpin.getValue();
		s.timesForCsv = timesForCsv;
		s.categories.putAll(savedCategories);
		for (int r = 0; r < categoryModel.getRowCount(); r++)
			s.categories.put(categoryKey(r), (Handling) categoryModel.getValueAt(r, 2));

		s.awardStyle = (AwardStyle) styleCombo.getSelectedItem();
		for (int i = 0; i < 3; i++) {
			s.tierNames[i] = tierFields[i].getText().trim();
			s.quotas[i] = ((Number) quotaSpins[i].getValue()).doubleValue();
		}
		s.quotaMode = (QuotaMode) quotaCombo.getSelectedItem();
		s.firstToSolve = ftsCheck.isSelected();
		s.champion = championCheck.isSelected();
		s.championCitation = championField.getText().trim();
		s.awardLogo = awardLogoField.getText().trim();
		s.starLogo = starLogoField.getText().trim();

		s.singleStep = (Integer) singleStepSpin.getValue();
		s.speed = ((Number) speedSpin.getValue()).doubleValue();
		s.advanceLine = (Integer) advanceLineSpin.getValue();
		s.awardLines = awardLinesCheck.isSelected();
		s.display = displayCombo.getSelectedIndex() + 1;
		Object font = fontCombo.getEditor().getItem();
		s.font = font == null ? "" : font.toString().trim();
		s.displayName = displayNameField.getText().trim();
		s.rowDisplayOffset = (Integer) rowOffsetSpin.getValue();
		s.pause = (Integer) pauseSpin.getValue();
		s.light = lightCheck.isSelected();
		s.test = testCheck.isSelected();
		s.info = infoCheck.isSelected();
		s.resolverDir = resolverDirField.getText().trim();
		return s;
	}

	private static final String EMPTY_CATEGORY = "（空）";

	private String categoryKey(int row) {
		String k = (String) categoryModel.getValueAt(row, 0);
		return EMPTY_CATEGORY.equals(k) ? "" : k;
	}

	private void updateModeEnabled() {
		boolean csv = csvMode.isSelected();
		submissionsField.setEnabled(csv);
		standingsField.setEnabled(csv);
		feedField.setEnabled(!csv);
		contestName.setEnabled(csv);
		startField.setEnabled(csv);
		durationSpin.setEnabled(csv);
		freezeSpin.setEnabled(csv);
		penaltySpin.setEnabled(csv);
		categoryTable.setEnabled(csv);
	}

	// ---------------------------------------------------------------- CSV loading

	private void reloadCsv() {
		String sub = submissionsField.getText().trim();
		String st = standingsField.getText().trim();
		if (sub.isEmpty() || st.isEmpty() || !new File(sub).isFile() || !new File(st).isFile()) {
			data = null;
			estimate = null;
			dataInfo.setText(" ");
			refreshTimeHint();
			return;
		}
		String key = csvKey(sub, st);
		dataInfo.setText("正在读取…");
		new SwingWorker<OjData, Void>() {
			@Override
			protected OjData doInBackground() throws Exception {
				return OjData.load(new File(sub), new File(st));
			}

			@Override
			protected void done() {
				try {
					showData(get(), key);
				} catch (Exception e) {
					data = null;
					estimate = null;
					dataInfo.setText("读取失败: " + rootMessage(e));
					refreshTimeHint();
				}
			}
		}.execute();
	}

	private static String csvKey(String submissions, String standings) {
		return new File(submissions).getAbsolutePath() + "\u0000" + new File(standings).getAbsolutePath();
	}

	private void showData(OjData d, String key) {
		data = d;
		estimate = ContestTimes.estimate(d);
		LocalDateTime first = d.submissions.get(0).time;
		LocalDateTime last = d.submissions.get(d.submissions.size() - 1).time;
		dataInfo.setText(d.participants.size() + " 人，" + d.submissions.size() + " 次提交，" + d.problems.size() + " 题（"
				+ d.problems.get(0) + "–" + d.problems.get(d.problems.size() - 1) + "），提交时间 "
				+ first.format(OjData.TIME_FORMAT) + " 至 " + last.format(OjData.TIME_FORMAT));

		loading = true;
		// the contest times belong to the data: new data gets a fresh estimate; the same data keeps
		// whatever the user set before
		if (!key.equals(timesForCsv) || startField.getText().isBlank() || (Integer) durationSpin.getValue() == 0) {
			startField.setText(estimate.start.format(OjData.TIME_FORMAT));
			durationSpin.setValue(estimate.durationMin);
			timesForCsv = key;
		}
		Map<String, Handling> current = new HashMap<>(savedCategories);
		for (int r = 0; r < categoryModel.getRowCount(); r++)
			current.put(categoryKey(r), (Handling) categoryModel.getValueAt(r, 2));
		categoryModel.setRowCount(0);
		for (String cat : d.getCategories()) {
			int count = 0;
			for (OjData.Participant p : d.participants)
				if (p.category.equals(cat))
					count++;
			Handling h = current.getOrDefault(cat, d.defaultHandling.get(cat));
			categoryModel.addRow(new Object[] { cat.isEmpty() ? EMPTY_CATEGORY : cat, count, h });
		}
		loading = false;
		refreshTimeHint();
		updatePreview();
	}

	/** Use the estimated contest times (the “按数据估计” button). */
	private void applyEstimate() {
		if (estimate == null) {
			error("还没有数据", "请先选择 submissions.csv 和 standings.csv。");
			return;
		}
		startField.setText(estimate.start.format(OjData.TIME_FORMAT));
		durationSpin.setValue(estimate.durationMin);
		timesForCsv = csvKey(submissionsField.getText().trim(), standingsField.getText().trim());
		refreshTimeHint();
	}

	/** Show the estimate and warn when the configured times disagree with the data. */
	private void refreshTimeHint() {
		if (estimate == null || data == null) {
			timeHint.setText(" ");
			return;
		}
		ContestTimes est = estimate;
		StringBuilder sb = new StringBuilder("<html>根据数据估计：开始 ").append(est.start.format(OjData.TIME_FORMAT));
		if (est.startFromStandings)
			sb.append("（").append(est.agreeing).append("/").append(est.solves).append(" 条通过记录一致）");
		else
			sb.append("（官方榜没有通过时间，按第一次提交估计）");
		sb.append("，时长 ").append(est.durationMin).append(" 分钟");

		LocalDateTime start = null;
		try {
			start = LocalDateTime.parse(startField.getText().trim(), OjData.TIME_FORMAT);
		} catch (Exception e) {
			sb.append("<br><span style='color:#c62828'>⚠ 开始时间格式不对，应为 2025-12-14 13:00:00</span>");
		}
		int duration = (Integer) durationSpin.getValue();
		if (start != null && duration > 0) {
			int[] out = ContestTimes.outside(data, start, duration * 60000L);
			if (out[0] + out[1] > 0)
				sb.append("<br>比赛时间外的提交会被忽略：开始前 ").append(out[0]).append(" 次，结束后 ").append(out[1])
						.append(" 次（如赛后补题）");
			if (est.startFromStandings && !start.equals(est.start))
				sb.append("<br><span style='color:#c62828'>⚠ 开始时间与官方榜推算的不一致，滚榜结果会对不上，可点“按数据估计”</span>");
			else if (est.lastOfficialSolveMs > duration * 60000L)
				sb.append("<br><span style='color:#c62828'>⚠ 时长短于官方榜最后一次通过的时间（第 ")
						.append((est.lastOfficialSolveMs + 59999L) / 60000L).append(" 分钟）</span>");
		}
		timeHint.setText(sb.append("</html>").toString());
	}

	// ---------------------------------------------------------------- actions

	/** What preparing the data produced. */
	private static class Prepared {
		File source;
		Contest contest;
		List<Award> awards;
		Verifier.Report report;
		List<String> warnings = new ArrayList<>();
	}

	private Prepared prepare(Settings s) throws Exception {
		Prepared p = new Prepared();
		File out = Launcher.defaultOutputDir(s);
		if (s.inputMode == InputMode.CSV) {
			if (!new File(s.submissionsCsv).isFile() || !new File(s.standingsCsv).isFile())
				throw new Exception("请先选择 submissions.csv 和 standings.csv");
			if (!s.startTime.isBlank())
				LocalDateTime.parse(s.startTime, OjData.TIME_FORMAT);
			OjData d = OjData.load(new File(s.submissionsCsv), new File(s.standingsCsv));
			PackageWriter.Result r = PackageWriter.write(d, s, out);
			p.report = Verifier.verify(d, s, out);
			p.contest = Verifier.load(out);
			p.awards = r.awards;
			p.warnings.addAll(r.warnings);
		} else {
			if (!new File(s.feedFile).isFile())
				throw new Exception("请先选择 event feed 文件");
			FeedAwards.Output o = FeedAwards.write(new File(s.feedFile), s, out);
			p.contest = o.contest;
			p.awards = o.awards;
		}
		p.source = out;
		return p;
	}

	private void preview() {
		Settings s = collect();
		saveLast();
		previewButton.setEnabled(false);
		new SwingWorker<Prepared, Void>() {
			@Override
			protected Prepared doInBackground() throws Exception {
				return prepare(s);
			}

			@Override
			protected void done() {
				previewButton.setEnabled(true);
				try {
					showPreview(get());
				} catch (Exception e) {
					error("预览失败", rootMessage(e));
				}
			}
		}.execute();
	}

	private void showPreview(Prepared p) {
		Map<String, List<String>> awardsByTeam = new HashMap<>();
		for (Award a : p.awards)
			for (String id : a.teamIds)
				awardsByTeam.computeIfAbsent(id, k -> new ArrayList<>()).add(a.citation);

		DefaultTableModel model = new DefaultTableModel(new Object[] { "名次", "姓名", "单位", "题数", "罚时", "奖项" }, 0) {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean isCellEditable(int r, int c) {
				return false;
			}
		};
		for (ITeam t : p.contest.getOrderedTeams()) {
			IStanding st = p.contest.getStanding(t);
			IOrganization org = p.contest.getOrganizationById(t.getOrganizationId());
			List<String> aw = awardsByTeam.get(t.getId());
			model.addRow(new Object[] { ContestUtil.formatRank(st), t.getActualDisplayName(), org == null ? "" : org.getName(),
					st.getNumSolved(), st.getTime() / 60000L, aw == null ? "" : String.join("、", aw) });
		}
		JTable table = new JTable(model);
		table.setAutoCreateRowSorter(false);
		table.setRowHeight(24);
		JScrollPane scroll = new JScrollPane(table);
		scroll.setPreferredSize(new Dimension(760, 420));

		JPanel panel = new JPanel(new BorderLayout(0, 8));
		panel.add(new JLabel(verdictText(p)), BorderLayout.NORTH);
		panel.add(scroll, BorderLayout.CENTER);
		JOptionPane.showMessageDialog(this, panel, "最终排名与获奖名单（请勿投屏）", JOptionPane.PLAIN_MESSAGE);
	}

	private static String verdictText(Prepared p) {
		StringBuilder sb = new StringBuilder("<html>");
		if (p.report != null) {
			if (p.report.isOk())
				sb.append("<b>核对通过</b>：与 standings.csv 完全一致（").append(p.report.checked).append(" 人）");
			else {
				sb.append("<b style='color:#c62828'>与 standings.csv 不一致，不能开始滚榜</b>");
				for (String h : p.report.hints)
					sb.append("<br><b>可能的原因：").append(escape(h)).append("</b>");
				sb.append("<br>不一致的选手：");
				int shown = 0;
				for (String e : p.report.errors)
					if (shown++ < 12)
						sb.append("<br>· ").append(escape(e));
				if (p.report.errors.size() > 12)
					sb.append("<br>……共 ").append(p.report.errors.size()).append(" 条，完整列表见运行日志");
			}
			for (String n : p.report.notes)
				sb.append("<br>").append(escape(n));
		} else
			sb.append("现成 event feed：排名由 Resolver 计算，奖项已按当前设置重新生成");
		for (String w : p.warnings)
			sb.append("<br>注意：").append(escape(w));
		return sb.append("</html>").toString();
	}

	private void run() {
		if (process != null && process.isAlive()) {
			error("滚榜正在进行", "请先关闭当前的滚榜窗口（Ctrl-Q），或点“停止滚榜”。");
			return;
		}
		Settings s = collect();
		saveLast();
		File resolverDir = Launcher.findResolverDir(s);
		if (resolverDir == null) {
			error("找不到 Resolver", "请在“滚榜参数”里选择 Resolver 文件夹（里面有 lib/resolver.jar）。");
			return;
		}
		runButton.setEnabled(false);
		log("正在生成比赛数据…");
		new SwingWorker<Prepared, Void>() {
			@Override
			protected Prepared doInBackground() throws Exception {
				return prepare(s);
			}

			@Override
			protected void done() {
				runButton.setEnabled(true);
				Prepared p;
				try {
					p = get();
				} catch (Exception e) {
					log("生成失败: " + rootMessage(e));
					error("生成失败", rootMessage(e));
					return;
				}
				for (String w : p.warnings)
					log("注意: " + w);
				if (p.report != null && !p.report.isOk()) {
					log("与 standings.csv 不一致，已停止:");
					for (String h : p.report.hints)
						log("  可能的原因: " + h);
					for (String e : p.report.errors)
						log("  " + e);
					JOptionPane.showMessageDialog(LauncherFrame.this, new JLabel(verdictText(p)), "与官方榜不一致，不能开始滚榜",
							JOptionPane.ERROR_MESSAGE);
					return;
				}
				if (p.report != null)
					log("核对通过：与 standings.csv 完全一致（" + p.report.checked + " 人）");
				log("已生成: " + p.source.getAbsolutePath());
				startResolver(s, resolverDir, p.source);
			}
		}.execute();
	}

	private void startResolver(Settings s, File resolverDir, File source) {
		try {
			log("启动: " + Launcher.describe(s, Launcher.command(s, resolverDir, source)));
			process = Launcher.start(s, resolverDir, source);
		} catch (Exception e) {
			error("无法启动 Resolver", rootMessage(e));
			return;
		}
		stopButton.setEnabled(true);
		Process proc = process;
		Thread t = new Thread(() -> {
			try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream(), Charset.defaultCharset()))) {
				String line;
				while ((line = r.readLine()) != null) {
					String l = line;
					SwingUtilities.invokeLater(() -> log(l));
				}
				int code = proc.waitFor();
				SwingUtilities.invokeLater(() -> {
					log("滚榜已结束（退出码 " + code + "）");
					stopButton.setEnabled(false);
				});
			} catch (Exception e) {
				// process gone
			}
		}, "resolver-output");
		t.setDaemon(true);
		t.start();
	}

	private void stop() {
		if (process != null && process.isAlive())
			process.destroy();
	}

	private void loadConfig() {
		JFileChooser fc = new JFileChooser();
		fc.setFileFilter(new FileNameExtensionFilter("启动器配置 (*.properties)", "properties"));
		if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION)
			return;
		try {
			apply(Settings.load(fc.getSelectedFile()));
			reloadCsv();
			updatePreview();
			log("已读取配置: " + fc.getSelectedFile());
		} catch (Exception e) {
			error("读取配置失败", rootMessage(e));
		}
	}

	private void saveConfig() {
		JFileChooser fc = new JFileChooser();
		fc.setFileFilter(new FileNameExtensionFilter("启动器配置 (*.properties)", "properties"));
		if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION)
			return;
		File f = fc.getSelectedFile();
		if (!f.getName().endsWith(".properties"))
			f = new File(f.getParentFile(), f.getName() + ".properties");
		try {
			collect().save(f);
			log("已保存配置: " + f);
		} catch (Exception e) {
			error("保存配置失败", rootMessage(e));
		}
	}

	private void saveLast() {
		try {
			collect().save(Settings.getDefaultFile());
		} catch (Exception e) {
			// not important
		}
	}

	private void updatePreview() {
		if (loading)
			return;
		refreshTimeHint();
		Settings s = collect();
		File dir = Launcher.findResolverDir(s);
		File source = Launcher.defaultOutputDir(s);
		commandArea.setText((dir == null ? "（未找到 Resolver 文件夹）\n" : "") + "cd "
				+ (dir == null ? "<Resolver 文件夹>" : dir.getAbsolutePath()) + "\n"
				+ Launcher.describe(s, Launcher.command(s, dir == null ? new File("<Resolver 文件夹>") : dir, source)));
		commandArea.setCaretPosition(0);
	}

	// ---------------------------------------------------------------- helpers

	private void log(String s) {
		logArea.append(s + "\n");
		logArea.setCaretPosition(logArea.getDocument().getLength());
	}

	private void error(String title, String msg) {
		JOptionPane.showMessageDialog(this, msg, title, JOptionPane.ERROR_MESSAGE);
	}

	private static String rootMessage(Throwable t) {
		while (t.getCause() != null)
			t = t.getCause();
		return t.getMessage() == null ? t.toString() : t.getMessage();
	}

	private static String escape(String s) {
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	/** Re-compute the command preview whenever any input changes. */
	private void watch(Component c) {
		if (c instanceof JTextField)
			((JTextField) c).getDocument().addDocumentListener(new DocumentListener() {
				@Override
				public void insertUpdate(DocumentEvent e) {
					changed(c);
				}

				@Override
				public void removeUpdate(DocumentEvent e) {
					changed(c);
				}

				@Override
				public void changedUpdate(DocumentEvent e) {
					changed(c);
				}
			});
		else if (c instanceof JSpinner)
			((JSpinner) c).addChangeListener(e -> updatePreview());
		else if (c instanceof JCheckBox)
			((JCheckBox) c).addActionListener(e -> updatePreview());
		else if (c instanceof JComboBox)
			((JComboBox<?>) c).addActionListener(e -> updatePreview());
		else if (c instanceof JRadioButton)
			((JRadioButton) c).addActionListener(e -> updatePreview());
		if (c instanceof Container && !(c instanceof JSpinner) && !(c instanceof JComboBox))
			for (Component child : ((Container) c).getComponents())
				watch(child);
	}

	private void changed(Component c) {
		if (c == submissionsField || c == standingsField) {
			if (!loading)
				SwingUtilities.invokeLater(this::reloadCsv);
		}
		SwingUtilities.invokeLater(this::updatePreview);
	}

	private JPanel fileRow(JTextField field, String ext, boolean csvPair) {
		JButton b = new JButton("选择…");
		b.addActionListener(e -> {
			JFileChooser fc = new JFileChooser(field.getText().isBlank() ? null : new File(field.getText()).getParentFile());
			if ("csv".equals(ext))
				fc.setFileFilter(new FileNameExtensionFilter("CSV 文件", "csv"));
			else if ("json".equals(ext))
				fc.setFileFilter(new FileNameExtensionFilter("event feed (*.json, *.ndjson)", "json", "ndjson"));
			else
				fc.setFileFilter(new FileNameExtensionFilter("图片 (png, svg, jpg)", "png", "svg", "jpg", "jpeg"));
			if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION)
				return;
			File f = fc.getSelectedFile();
			loading = true;
			field.setText(f.getAbsolutePath());
			if (csvPair) {
				// picking one of the pair fills in the other if it sits in the same folder
				JTextField other = field == submissionsField ? standingsField : submissionsField;
				String otherName = field == submissionsField ? "standings.csv" : "submissions.csv";
				File sibling = new File(f.getParentFile(), otherName);
				if (other.getText().isBlank() && sibling.isFile())
					other.setText(sibling.getAbsolutePath());
			}
			loading = false;
			reloadCsv();
			updatePreview();
		});
		return row(field, b);
	}

	private JPanel dirRow(JTextField field, String hint) {
		JButton b = new JButton("选择…");
		b.addActionListener(e -> {
			JFileChooser fc = new JFileChooser();
			fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
			if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION)
				field.setText(fc.getSelectedFile().getAbsolutePath());
		});
		field.putClientProperty("JTextField.placeholderText", hint);
		return row(field, b);
	}

	private static JSpinner intSpinner(int value, int min, int max) {
		JSpinner s = new JSpinner(new SpinnerNumberModel(value, min, max, 1));
		((JSpinner.DefaultEditor) s.getEditor()).getTextField().setColumns(4);
		return s;
	}

	private static JSpinner doubleSpinner(double value) {
		JSpinner s = new JSpinner(new SpinnerNumberModel(value, 0.0, 1000.0, 1.0));
		((JSpinner.DefaultEditor) s.getEditor()).getTextField().setColumns(4);
		return s;
	}

	private static JPanel row(JComponent... parts) {
		JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
		for (JComponent c : parts)
			p.add(c);
		return p;
	}

	private static JPanel stack(JComponent... parts) {
		JPanel p = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = 1;
		c.insets = new Insets(4, 4, 4, 4);
		for (int i = 0; i < parts.length; i++) {
			c.gridy = i;
			if (i == parts.length - 1) {
				c.weighty = 1;
				c.anchor = GridBagConstraints.NORTH;
				if (parts[i] instanceof JPanel && ((JPanel) parts[i]).getLayout() instanceof BorderLayout)
					c.fill = GridBagConstraints.BOTH;
			}
			p.add(parts[i], c);
		}
		return p;
	}

	private static JScrollPane wrap(JPanel p) {
		JScrollPane s = new JScrollPane(p);
		s.setBorder(BorderFactory.createEmptyBorder());
		s.getVerticalScrollBar().setUnitIncrement(16);
		return s;
	}

	/** A titled two-column form. */
	private static class Form extends JPanel {
		private static final long serialVersionUID = 1L;
		private int rows;

		Form(String title) {
			super(new GridBagLayout());
			setBorder(new TitledBorder(title));
		}

		void row(String label, JComponent c) {
			GridBagConstraints g = new GridBagConstraints();
			g.gridy = rows++;
			g.insets = new Insets(3, 6, 3, 6);
			g.anchor = GridBagConstraints.WEST;
			g.gridx = 0;
			add(new JLabel(label), g);
			g.gridx = 1;
			g.weightx = 1;
			g.fill = GridBagConstraints.HORIZONTAL;
			add(c, g);
		}

		void row(JComponent c) {
			row("", c);
		}
	}
}

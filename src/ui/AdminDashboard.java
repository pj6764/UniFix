package ui;

import dao.IssueDAO;
import dao.IssueDAOInterface;
import exceptions.UniFixDatabaseException;
import models.Issue;
import models.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Admin Dashboard for UniFix.
 * Allows campus authorities to view crowdsourced issues prioritized by upvotes,
 * monitor live summary metrics, filter and search complaints in real time,
 * update resolution statuses, and export filtered reports to CSV.
 */
public class AdminDashboard extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final int AUTO_REFRESH_SECONDS = 20;

    private final transient User adminUser;
    private final transient IssueDAOInterface issueDAO;
    private final transient ScheduledExecutorService autoRefreshExecutor;

    private JTable issueTable;
    private DefaultTableModel tableModel;

    private transient List<Issue> filteredIssueList = new ArrayList<>();
    private transient List<Issue> displayedIssueList = new ArrayList<>();

    private JComboBox<String> statusFilterCombo;
    private JComboBox<String> categoryFilterCombo;
    private JComboBox<String> updateStatusCombo;
    private JTextField searchField;

    // Live summary labels
    private JLabel totalCountLabel;
    private JLabel pendingCountLabel;
    private JLabel inProgressCountLabel;
    private JLabel resolvedCountLabel;
    private JLabel topCategoryLabel;

    private JLabel selectedIssueInfoLabel;
    private JLabel statusFeedbackLabel;

    /**
     * Constructs the Admin Dashboard for the authenticated administrator.
     *
     * @param admin Logged-in administrator user
     */
    public AdminDashboard(User admin) {
        this.adminUser = admin;
        this.issueDAO = new IssueDAO();
        this.autoRefreshExecutor = createAutoRefreshExecutor();
        initComponents();
        loadIssues();
        startAutoRefresh();
    }

    private ScheduledExecutorService createAutoRefreshExecutor() {
        return Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "UniFix-Admin-AutoRefresh");
            t.setDaemon(true);
            return t;
        });
    }

    private void startAutoRefresh() {
        autoRefreshExecutor.scheduleAtFixedRate(
            () -> SwingUtilities.invokeLater(this::loadIssues),
            AUTO_REFRESH_SECONDS,
            AUTO_REFRESH_SECONDS,
            TimeUnit.SECONDS
        );
    }

    @Override
    public void dispose() {
        autoRefreshExecutor.shutdownNow();
        super.dispose();
    }

    private void initComponents() {
        setTitle("UniFix - Administrative Resolution Dashboard (" + adminUser.getName() + ")");
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setSize(1080, 720);
        setLocationRelativeTo(null);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                autoRefreshExecutor.shutdownNow();
                System.exit(0);
            }
        });

        JPanel contentPane = new JPanel(new BorderLayout(10, 10));
        contentPane.setBorder(new EmptyBorder(15, 15, 15, 15));
        contentPane.setBackground(new Color(245, 247, 250));

        // 1. Header + Live Summary Strip
        JPanel northContainer = new JPanel(new BorderLayout(8, 8));
        northContainer.setOpaque(false);

        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(Color.WHITE);
        topBar.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(220, 224, 230), 1),
            new EmptyBorder(12, 16, 12, 16)
        ));

        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        titlePanel.setOpaque(false);
        JLabel titleLabel = new JLabel("UniFix Administration");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        titleLabel.setForeground(new Color(180, 40, 40));

        JLabel welcomeLabel = new JLabel("| Authority: " + adminUser.getName() + " (" + adminUser.getEmail() + ")");
        welcomeLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        welcomeLabel.setForeground(new Color(100, 105, 115));

        titlePanel.add(titleLabel);
        titlePanel.add(welcomeLabel);

        JButton logoutBtn = UIUtils.createDangerButton("Logout", new Dimension(85, 32));
        logoutBtn.addActionListener(this::handleLogout);

        topBar.add(titlePanel, BorderLayout.WEST);
        topBar.add(logoutBtn, BorderLayout.EAST);

        // Live Summary Banner
        JPanel summaryBanner = new JPanel(new GridLayout(1, 5, 10, 0));
        summaryBanner.setOpaque(false);

        totalCountLabel = createSummaryCard("Total Issues", "0", new Color(24, 76, 120), summaryBanner);
        pendingCountLabel = createSummaryCard("Pending", "0", new Color(190, 90, 20), summaryBanner);
        inProgressCountLabel = createSummaryCard("In Progress", "0", new Color(30, 100, 200), summaryBanner);
        resolvedCountLabel = createSummaryCard("Resolved", "0", new Color(25, 135, 84), summaryBanner);
        topCategoryLabel = createSummaryCard("Top Category", "None", new Color(95, 60, 150), summaryBanner);

        northContainer.add(topBar, BorderLayout.NORTH);
        northContainer.add(summaryBanner, BorderLayout.SOUTH);
        contentPane.add(northContainer, BorderLayout.NORTH);

        // 2. Filter & Search Bar
        JPanel filterPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        filterPanel.setBackground(Color.WHITE);
        filterPanel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(225, 230, 235), 1),
            new EmptyBorder(4, 10, 4, 10)
        ));

        JLabel searchLabel = new JLabel("Search:");
        searchLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        searchField = new JTextField(16);
        searchField.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        searchField.setToolTipText("Search by title, location, category, or reporter");
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                applySearchFilter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                applySearchFilter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                applySearchFilter();
            }
        });

        JLabel filterCategoryLabel = new JLabel("Category:");
        filterCategoryLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        String[] categories = {"All", "Hostel", "Mess", "IT", "Sanitation", "Infrastructure"};
        categoryFilterCombo = new JComboBox<>(categories);
        categoryFilterCombo.addActionListener(e -> loadIssues());

        JLabel filterStatusLabel = new JLabel("Status:");
        filterStatusLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        String[] statuses = {"All", "PENDING", "IN_PROGRESS", "RESOLVED"};
        statusFilterCombo = new JComboBox<>(statuses);
        statusFilterCombo.addActionListener(e -> loadIssues());

        JButton resetFiltersBtn = UIUtils.createSecondaryButton("Reset Filters", null);
        resetFiltersBtn.addActionListener(e -> {
            searchField.setText("");
            categoryFilterCombo.setSelectedIndex(0);
            statusFilterCombo.setSelectedIndex(0);
            loadIssues();
        });

        JButton refreshBtn = UIUtils.createSecondaryButton("Refresh", null);
        refreshBtn.addActionListener(e -> loadIssues());

        JButton exportCsvBtn = UIUtils.createSuccessButton("Export Report (CSV)", null);
        exportCsvBtn.addActionListener(this::handleExportCsv);

        filterPanel.add(searchLabel);
        filterPanel.add(searchField);
        filterPanel.add(filterCategoryLabel);
        filterPanel.add(categoryFilterCombo);
        filterPanel.add(filterStatusLabel);
        filterPanel.add(statusFilterCombo);
        filterPanel.add(resetFiltersBtn);
        filterPanel.add(refreshBtn);
        filterPanel.add(exportCsvBtn);

        // 3. Center Table
        JPanel centerPanel = new JPanel(new BorderLayout(5, 5));
        centerPanel.setOpaque(false);
        centerPanel.add(filterPanel, BorderLayout.NORTH);

        String[] columns = {"ID", "Urgency (Upvotes)", "Title", "Category", "Location", "Status", "Reporter", "Reported Date"};
        tableModel = new DefaultTableModel(columns, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        issueTable = new JTable(tableModel);
        issueTable.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        issueTable.setRowHeight(28);
        issueTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        issueTable.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
        issueTable.getTableHeader().setBackground(new Color(235, 240, 245));

        issueTable.getColumnModel().getColumn(0).setPreferredWidth(45);
        issueTable.getColumnModel().getColumn(1).setPreferredWidth(120);
        issueTable.getColumnModel().getColumn(2).setPreferredWidth(230);
        issueTable.getColumnModel().getColumn(3).setPreferredWidth(95);
        issueTable.getColumnModel().getColumn(4).setPreferredWidth(135);
        issueTable.getColumnModel().getColumn(5).setPreferredWidth(100);
        issueTable.getColumnModel().getColumn(6).setPreferredWidth(110);
        issueTable.getColumnModel().getColumn(7).setPreferredWidth(120);

        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        issueTable.getColumnModel().getColumn(0).setCellRenderer(centerRenderer);
        issueTable.getColumnModel().getColumn(1).setCellRenderer(centerRenderer);

        JScrollPane scrollPane = new JScrollPane(issueTable);
        scrollPane.setBorder(BorderFactory.createLineBorder(new Color(220, 224, 230), 1));
        centerPanel.add(scrollPane, BorderLayout.CENTER);

        issueTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateSelectedIssueControls();
            }
        });

        issueTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent evt) {
                if (evt.getClickCount() == 2) {
                    viewSelectedIssueDetails();
                }
            }
        });

        contentPane.add(centerPanel, BorderLayout.CENTER);

        // 4. South Controls & Status Update Panel
        JPanel southPanel = new JPanel(new BorderLayout(8, 8));
        southPanel.setBackground(Color.WHITE);
        southPanel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(220, 224, 230), 1),
            new EmptyBorder(12, 16, 12, 16)
        ));

        JPanel actionControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        actionControls.setOpaque(false);

        JLabel updateLabel = new JLabel("Update Selected Issue Status:");
        updateLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));

        updateStatusCombo = new JComboBox<>(new String[]{"PENDING", "IN_PROGRESS", "RESOLVED"});
        updateStatusCombo.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        JButton updateStatusBtn = UIUtils.createPrimaryButton("Save Status Change", null);
        updateStatusBtn.addActionListener(this::handleStatusUpdate);

        JButton viewDetailsBtn = UIUtils.createSecondaryButton("View Full Details", null);
        viewDetailsBtn.addActionListener(e -> viewSelectedIssueDetails());

        actionControls.add(updateLabel);
        actionControls.add(updateStatusCombo);
        actionControls.add(updateStatusBtn);
        actionControls.add(viewDetailsBtn);

        JPanel infoPanel = new JPanel(new GridLayout(2, 1, 2, 2));
        infoPanel.setOpaque(false);
        selectedIssueInfoLabel = new JLabel("No issue currently selected.");
        selectedIssueInfoLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        selectedIssueInfoLabel.setForeground(new Color(70, 75, 85));

        statusFeedbackLabel = new JLabel("Displaying campus issues prioritized by student upvotes. Auto-sync runs every 20s.");
        statusFeedbackLabel.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        statusFeedbackLabel.setForeground(new Color(110, 115, 125));

        infoPanel.add(selectedIssueInfoLabel);
        infoPanel.add(statusFeedbackLabel);

        southPanel.add(actionControls, BorderLayout.NORTH);
        southPanel.add(infoPanel, BorderLayout.SOUTH);
        contentPane.add(southPanel, BorderLayout.SOUTH);

        setContentPane(contentPane);
    }

    private JLabel createSummaryCard(String labelText, String initialValue, Color accentColor, JPanel parent) {
        JPanel card = new JPanel(new BorderLayout(2, 4));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 4, 0, 0, accentColor),
            BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(225, 230, 235), 1),
                new EmptyBorder(8, 12, 8, 12)
            )
        ));

        JLabel title = new JLabel(labelText);
        title.setFont(new Font("Segoe UI", Font.BOLD, 11));
        title.setForeground(new Color(105, 112, 122));

        JLabel value = new JLabel(initialValue);
        value.setFont(new Font("Segoe UI", Font.BOLD, 16));
        value.setForeground(accentColor);

        card.add(title, BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        parent.add(card);
        return value;
    }

    private void loadIssues() {
        String category = (String) categoryFilterCombo.getSelectedItem();
        String status = (String) statusFilterCombo.getSelectedItem();
        statusFeedbackLabel.setText("Syncing issues & metrics in background worker thread...");

        SwingWorker<DashboardSnapshot, Void> worker = new SwingWorker<>() {
            @Override
            protected DashboardSnapshot doInBackground() throws UniFixDatabaseException {
                List<Issue> issues = issueDAO.getFilteredIssues(category, status, true);
                Map<String, Integer> statusCounts = issueDAO.getIssueCountByStatus();
                String topCategory = issueDAO.getTopCategory();
                return new DashboardSnapshot(issues, statusCounts, topCategory);
            }

            @Override
            protected void done() {
                try {
                    DashboardSnapshot snapshot = get();
                    filteredIssueList = snapshot.issues;
                    updateSummaryBanner(snapshot.statusCounts, snapshot.topCategory);
                    applySearchFilter();
                } catch (Exception e) {
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    statusFeedbackLabel.setText("Error syncing issues: " + cause.getMessage());
                }
            }
        };
        worker.execute();
    }

    private void updateSummaryBanner(Map<String, Integer> counts, String topCategory) {
        totalCountLabel.setText(String.valueOf(counts.getOrDefault("TOTAL", 0)));
        pendingCountLabel.setText(String.valueOf(counts.getOrDefault("PENDING", 0)));
        inProgressCountLabel.setText(String.valueOf(counts.getOrDefault("IN_PROGRESS", 0)));
        resolvedCountLabel.setText(String.valueOf(counts.getOrDefault("RESOLVED", 0)));
        topCategoryLabel.setText(topCategory != null ? topCategory : "None");
    }

    private void applySearchFilter() {
        Issue previouslySelected = getSelectedIssue();
        int prevId = previouslySelected != null ? previouslySelected.getIssueId() : -1;

        String query = searchField != null ? searchField.getText().trim().toLowerCase(Locale.ROOT) : "";
        displayedIssueList = new ArrayList<>();
        for (Issue issue : filteredIssueList) {
            if (query.isEmpty() || matchesSearch(issue, query)) {
                displayedIssueList.add(issue);
            }
        }

        tableModel.setRowCount(0);
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        int rowToSelect = -1;

        for (int i = 0; i < displayedIssueList.size(); i++) {
            Issue issue = displayedIssueList.get(i);
            String dateStr = issue.getCreatedAt() != null ? dateFormat.format(issue.getCreatedAt()) : "N/A";
            tableModel.addRow(new Object[]{
                issue.getIssueId(),
                "★ " + issue.getUpvotes() + " upvotes",
                issue.getTitle(),
                issue.getCategory(),
                issue.getLocation(),
                issue.getStatus(),
                issue.getCreatorName(),
                dateStr
            });
            if (issue.getIssueId() == prevId) {
                rowToSelect = i;
            }
        }

        if (rowToSelect >= 0) {
            issueTable.setRowSelectionInterval(rowToSelect, rowToSelect);
        }

        statusFeedbackLabel.setText("Showing " + displayedIssueList.size() + " of " + filteredIssueList.size()
            + " filtered issue(s). Auto-sync every " + AUTO_REFRESH_SECONDS + "s.");
        updateSelectedIssueControls();
    }

    private boolean matchesSearch(Issue issue, String query) {
        return containsIgnoreCase(issue.getTitle(), query)
            || containsIgnoreCase(issue.getLocation(), query)
            || containsIgnoreCase(issue.getCategory(), query)
            || containsIgnoreCase(issue.getCreatorName(), query);
    }

    private boolean containsIgnoreCase(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private Issue getSelectedIssue() {
        int selectedRow = issueTable.getSelectedRow();
        if (selectedRow == -1 || displayedIssueList == null || selectedRow >= displayedIssueList.size()) {
            return null;
        }
        return displayedIssueList.get(selectedRow);
    }

    private void updateSelectedIssueControls() {
        Issue selected = getSelectedIssue();
        if (selected != null) {
            selectedIssueInfoLabel.setText("Selected: #" + selected.getIssueId() + " - " + selected.getTitle()
                + " [Location: " + selected.getLocation() + " | Current Status: " + selected.getStatus() + "]");
            updateStatusCombo.setSelectedItem(selected.getStatus());
        } else {
            selectedIssueInfoLabel.setText("No issue selected. Click a table row to view or update status.");
        }
    }

    private void handleStatusUpdate(ActionEvent e) {
        Issue selected = getSelectedIssue();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Please select an issue from the table first.", "Selection Required", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String newStatus = (String) updateStatusCombo.getSelectedItem();
        if (newStatus != null && newStatus.equalsIgnoreCase(selected.getStatus())) {
            JOptionPane.showMessageDialog(this, "The issue is already marked as " + newStatus + ".", "Notice", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(
            this,
            "Change status of Issue #" + selected.getIssueId() + " from " + selected.getStatus() + " to " + newStatus + "?",
            "Confirm Status Update",
            JOptionPane.YES_NO_OPTION
        );

        if (confirm == JOptionPane.YES_OPTION) {
            try {
                boolean success = issueDAO.updateIssueStatus(selected.getIssueId(), newStatus);
                if (success) {
                    JOptionPane.showMessageDialog(this, "Issue #" + selected.getIssueId() + " status updated to " + newStatus + ".", "Status Updated", JOptionPane.INFORMATION_MESSAGE);
                    loadIssues();
                } else {
                    JOptionPane.showMessageDialog(this, "Issue record not found or could not be updated.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            } catch (UniFixDatabaseException ex) {
                JOptionPane.showMessageDialog(this, "Database error updating status:\n" + ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void handleExportCsv(ActionEvent e) {
        if (displayedIssueList == null || displayedIssueList.isEmpty()) {
            JOptionPane.showMessageDialog(this, "There are no issues currently displayed to export.", "Export Notice", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Export Campus Issues Report (CSV)");
        fileChooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        fileChooser.setSelectedFile(new File("unifix_issues_report_" + timestamp + ".csv"));

        int selection = fileChooser.showSaveDialog(this);
        if (selection != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File targetFile = fileChooser.getSelectedFile();
        if (!targetFile.getName().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            targetFile = new File(targetFile.getParentFile(), targetFile.getName() + ".csv");
        }

        try {
            exportIssuesToCsv(displayedIssueList, targetFile);
            JOptionPane.showMessageDialog(
                this,
                "Successfully exported " + displayedIssueList.size() + " issue(s) to:\n" + targetFile.getAbsolutePath(),
                "Export Complete",
                JOptionPane.INFORMATION_MESSAGE
            );
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Failed to write CSV file:\n" + ex.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Writes a list of campus issues to a CSV file using a {@link BufferedWriter}.
     * Public for automated verification testing.
     *
     * @param issues     Issues to write
     * @param targetFile Destination CSV file
     * @throws IOException if writing to disk fails
     */
    public static void exportIssuesToCsv(List<Issue> issues, File targetFile) throws IOException {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(targetFile, StandardCharsets.UTF_8))) {
            writer.write("Issue ID,Title,Category,Location,Status,Upvotes,Reported By,Created At,Description");
            writer.newLine();
            for (Issue issue : issues) {
                String dateStr = issue.getCreatedAt() != null ? dateFormat.format(issue.getCreatedAt()) : "";
                writer.write(String.join(",",
                    String.valueOf(issue.getIssueId()),
                    escapeCsv(issue.getTitle()),
                    escapeCsv(issue.getCategory()),
                    escapeCsv(issue.getLocation()),
                    escapeCsv(issue.getStatus()),
                    String.valueOf(issue.getUpvotes()),
                    escapeCsv(issue.getCreatorName()),
                    escapeCsv(dateStr),
                    escapeCsv(issue.getDescription())
                ));
                writer.newLine();
            }
        }
    }

    private static String escapeCsv(String field) {
        if (field == null) {
            return "\"\"";
        }
        String sanitized = field.replace("\r\n", " ").replace("\n", " ").replace("\"", "\"\"");
        return "\"" + sanitized + "\"";
    }

    private void viewSelectedIssueDetails() {
        Issue selected = getSelectedIssue();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Please select an issue to view details.", "Selection Required", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JDialog detailsDialog = new JDialog(this, "Admin View: Issue #" + selected.getIssueId() + " - " + selected.getTitle(), true);
        detailsDialog.setSize(540, 450);
        detailsDialog.setLocationRelativeTo(this);

        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));
        panel.setBackground(Color.WHITE);

        JPanel metaPanel = new JPanel(new GridLayout(4, 2, 8, 8));
        metaPanel.setOpaque(false);
        metaPanel.add(new JLabel("Category: " + selected.getCategory()));
        metaPanel.add(new JLabel("Status: " + selected.getStatus()));
        metaPanel.add(new JLabel("Location: " + selected.getLocation()));
        metaPanel.add(new JLabel("Crowdsourced Upvotes: " + selected.getUpvotes()));
        metaPanel.add(new JLabel("Reported By: " + selected.getCreatorName()));
        metaPanel.add(new JLabel("Date: " + selected.getCreatedAt()));

        JTextArea descArea = new JTextArea(selected.getDescription());
        descArea.setWrapStyleWord(true);
        descArea.setLineWrap(true);
        descArea.setEditable(false);
        descArea.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        JScrollPane descScroll = new JScrollPane(descArea);
        descScroll.setBorder(BorderFactory.createTitledBorder("Full Problem Description"));

        JButton closeBtn = UIUtils.createSecondaryButton("Close", new Dimension(90, 32));
        closeBtn.addActionListener(e -> detailsDialog.dispose());

        panel.add(metaPanel, BorderLayout.NORTH);
        panel.add(descScroll, BorderLayout.CENTER);
        panel.add(closeBtn, BorderLayout.SOUTH);

        detailsDialog.setContentPane(panel);
        detailsDialog.setVisible(true);
    }

    private void handleLogout(ActionEvent e) {
        int confirm = JOptionPane.showConfirmDialog(this, "Are you sure you want to log out of the Admin portal?", "Logout", JOptionPane.YES_NO_OPTION);
        if (confirm == JOptionPane.YES_OPTION) {
            this.dispose();
            SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
        }
    }

    private static final class DashboardSnapshot {
        final List<Issue> issues;
        final Map<String, Integer> statusCounts;
        final String topCategory;

        DashboardSnapshot(List<Issue> issues, Map<String, Integer> statusCounts, String topCategory) {
            this.issues = issues;
            this.statusCounts = statusCounts;
            this.topCategory = topCategory;
        }
    }
}

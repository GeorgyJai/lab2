package com.distributedapp.services;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SqliteService {
    private final String connectionString;
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    
    static {
        try {
            // Explicitly load SQLite JDBC driver
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("SQLite JDBC driver not found", e);
        }
    }
    
    public SqliteService(String connectionString) {
        this.connectionString = connectionString;
    }
    
    public void initialize() throws SQLException {
        try (Connection conn = DriverManager.getConnection(connectionString);
             Statement stmt = conn.createStatement()) {
            
            String sql = """
                CREATE TABLE IF NOT EXISTS SportsData (
                    athlete_first_name TEXT NOT NULL,
                    athlete_last_name TEXT NOT NULL,
                    athlete_age INTEGER NOT NULL,
                    athlete_country TEXT NOT NULL,
                    team_name TEXT NOT NULL,
                    team_city TEXT NOT NULL,
                    team_founded_year INTEGER NOT NULL,
                    athlete_join_date TEXT NOT NULL,
                    sport_name TEXT NOT NULL,
                    sport_is_team INTEGER NOT NULL,
                    sport_discipline TEXT,
                    competition_name TEXT NOT NULL,
                    competition_start_date TEXT NOT NULL,
                    competition_end_date TEXT,
                    event_name TEXT,
                    event_date TEXT NOT NULL,
                    venue_name TEXT NOT NULL,
                    venue_city TEXT NOT NULL,
                    result_placement INTEGER NOT NULL,
                    result_score TEXT NOT NULL
                )
                """;
            stmt.execute(sql);
        }
    }
    
    public void insertSportsData(String athleteFirstName, String athleteLastName, int athleteAge, String athleteCountry,
                                 String teamName, String teamCity, int teamFoundedYear, String athleteJoinDate,
                                 String sportName, int sportIsTeam, String sportDiscipline,
                                 String competitionName, String competitionStartDate, String competitionEndDate,
                                 String eventName, String eventDate, String venueName, String venueCity,
                                 int resultPlacement, String resultScore) throws SQLException {
        String sql = """
            INSERT INTO SportsData (
                athlete_first_name, athlete_last_name, athlete_age, athlete_country,
                team_name, team_city, team_founded_year, athlete_join_date,
                sport_name, sport_is_team, sport_discipline,
                competition_name, competition_start_date, competition_end_date,
                event_name, event_date, venue_name, venue_city,
                result_placement, result_score
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        
        try (Connection conn = DriverManager.getConnection(connectionString);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, athleteFirstName);
            pstmt.setString(2, athleteLastName);
            pstmt.setInt(3, athleteAge);
            pstmt.setString(4, athleteCountry);
            pstmt.setString(5, teamName);
            pstmt.setString(6, teamCity);
            pstmt.setInt(7, teamFoundedYear);
            pstmt.setString(8, athleteJoinDate);
            pstmt.setString(9, sportName);
            pstmt.setInt(10, sportIsTeam);
            pstmt.setString(11, sportDiscipline);
            pstmt.setString(12, competitionName);
            pstmt.setString(13, competitionStartDate);
            pstmt.setString(14, competitionEndDate);
            pstmt.setString(15, eventName);
            pstmt.setString(16, eventDate);
            pstmt.setString(17, venueName);
            pstmt.setString(18, venueCity);
            pstmt.setInt(19, resultPlacement);
            pstmt.setString(20, resultScore);
            
            pstmt.executeUpdate();
        }
    }
    
    public void insertSampleData() throws SQLException {
        // Clear existing data to avoid duplication
        try (Connection conn = DriverManager.getConnection(connectionString);
             Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM SportsData");
        }
        
        // Insert sample sports data
        insertSportsData("Иван", "Петров", 25, "Россия", "Спартак", "Москва", 1922, "2020-01-15",
            "Легкая атлетика", 0, "Бег на 100 метров", "Чемпионат России по легкой атлетике 2024", "2024-06-15", "2024-06-16",
            "День 1", "2024-06-15", "Лужники", "Москва", 1, "9.85");
        
        insertSportsData("Мария", "Иванова", 23, "Россия", "Спартак", "Москва", 1922, "2021-03-10",
            "Легкая атлетика", 0, "Бег на 100 метров", "Чемпионат России по легкой атлетике 2024", "2024-06-15", "2024-06-16",
            "День 1", "2024-06-15", "Лужники", "Москва", 2, "10.95");
        
        insertSportsData("Алексей", "Сидоров", 27, "Россия", "Динамо", "Москва", 1923, "2019-07-20",
            "Легкая атлетика", 0, "Бег на 100 метров", "Чемпионат России по легкой атлетике 2024", "2024-06-15", "2024-06-16",
            "День 1", "2024-06-15", "Лужники", "Москва", 3, "9.92");
        
        insertSportsData("Елена", "Смирнова", 24, "Россия", "Динамо", "Санкт-Петербург", 1923, "2020-05-12",
            "Легкая атлетика", 0, "Бег на 100 метров", "Чемпионат России по легкой атлетике 2024", "2024-06-15", "2024-06-16",
            "День 1", "2024-06-15", "Лужники", "Москва", 4, "11.12");
        
        insertSportsData("Иван", "Петров", 25, "Россия", "Спартак", "Москва", 1922, "2020-01-15",
            "Легкая атлетика", 0, "Бег на 100 метров", "Кубок Европы 2024", "2024-08-20", null,
            null, "2024-08-20", "Олимпийский стадион", "Берлин", 2, "9.92");
        
        insertSportsData("Алексей", "Сидоров", 27, "Россия", "Динамо", "Москва", 1923, "2019-07-20",
            "Легкая атлетика", 0, "Бег на 100 метров", "Кубок Европы 2024", "2024-08-20", null,
            null, "2024-08-20", "Олимпийский стадион", "Берлин", 5, "10.01");
        
        insertSportsData("Джон", "Смит", 28, "Великобритания", "Челси", "Лондон", 1905, "2017-04-15",
            "Легкая атлетика", 0, "Бег на 100 метров", "Кубок Европы 2024", "2024-08-20", null,
            null, "2024-08-20", "Олимпийский стадион", "Берлин", 1, "9.87");
        
        insertSportsData("Пьер", "Дюпон", 26, "Франция", "ПСЖ", "Париж", 1970, "2019-06-10",
            "Легкая атлетика", 0, "Бег на 100 метров", "Кубок Европы 2024", "2024-08-20", null,
            null, "2024-08-20", "Олимпийский стадион", "Берлин", 3, "9.95");
        
        insertSportsData("Мария", "Иванова", 23, "Россия", "Спартак", "Москва", 1922, "2021-03-10",
            "Легкая атлетика", 0, "Прыжки в длину", "Чемпионат России по легкой атлетике 2024", "2024-06-15", "2024-06-16",
            "День 2", "2024-06-16", "Старт", "Реутов", 1, "6.85");
        
        insertSportsData("Елена", "Смирнова", 24, "Россия", "Динамо", "Санкт-Петербург", 1923, "2020-05-12",
            "Легкая атлетика", 0, "Прыжки в длину", "Чемпионат России по легкой атлетике 2024", "2024-06-15", "2024-06-16",
            "День 2", "2024-06-16", "Старт", "Реутов", 2, "6.72");
        
        insertSportsData("Анна", "Волкова", 22, "Россия", "ЦСКА", "Москва", 1911, "2022-01-20",
            "Легкая атлетика", 0, "Прыжки в длину", "Чемпионат России по легкой атлетике 2024", "2024-06-15", "2024-06-16",
            "День 2", "2024-06-16", "Старт", "Реутов", 3, "6.58");
        
        insertSportsData("Дмитрий", "Козлов", 26, "Россия", "ЦСКА", "Москва", 1911, "2018-09-01",
            "Плавание", 0, "100 метров вольный стиль", "Чемпионат России по плаванию 2024", "2024-07-10", "2024-07-10",
            null, "2024-07-10", "Водный дворец", "Казань", 1, "47.85");
        
        insertSportsData("Сергей", "Морозов", 24, "Россия", "Динамо", "Москва", 1923, "2020-02-15",
            "Плавание", 0, "100 метров вольный стиль", "Чемпионат России по плаванию 2024", "2024-07-10", "2024-07-10",
            null, "2024-07-10", "Водный дворец", "Казань", 2, "48.12");
        
        insertSportsData("Андрей", "Новиков", 25, "Россия", "Спартак", "Москва", 1922, "2019-08-05",
            "Плавание", 0, "100 метров вольный стиль", "Чемпионат России по плаванию 2024", "2024-07-10", "2024-07-10",
            null, "2024-07-10", "Водный дворец", "Казань", 3, "48.45");
        
        insertSportsData("Ольга", "Белова", 22, "Россия", "Динамо", "Санкт-Петербург", 1923, "2021-04-12",
            "Плавание", 0, "100 метров вольный стиль", "Чемпионат России по плаванию 2024", "2024-07-10", "2024-07-10",
            null, "2024-07-10", "Водный дворец", "Казань", 4, "52.78");
        
        insertSportsData("Дмитрий", "Козлов", 26, "Россия", "ЦСКА", "Москва", 1911, "2018-09-01",
            "Плавание", 0, "100 метров вольный стиль", "Кубок мира по плаванию 2024", "2024-09-15", "2024-09-15",
            null, "2024-09-15", "Олимпийский бассейн", "Токио", 3, "48.05");
        
        insertSportsData("Майкл", "Джонсон", 27, "США", "Калифорния Акватикс", "Лос-Анджелес", 1995, "2018-01-10",
            "Плавание", 0, "100 метров вольный стиль", "Кубок мира по плаванию 2024", "2024-09-15", "2024-09-15",
            null, "2024-09-15", "Олимпийский бассейн", "Токио", 1, "47.12");
        
        insertSportsData("Кайл", "Чалмерс", 26, "Австралия", "Сидней Свиммерс", "Сидней", 2000, "2016-05-20",
            "Плавание", 0, "100 метров вольный стиль", "Кубок мира по плаванию 2024", "2024-09-15", "2024-09-15",
            null, "2024-09-15", "Олимпийский бассейн", "Токио", 2, "47.58");
        
        insertSportsData("Артем", "Дзюба", 35, "Россия", "Зенит", "Санкт-Петербург", 1925, "2015-07-01",
            "Футбол", 1, null, "Чемпионат России по футболу 2024", "2024-03-01", "2024-12-15",
            "Тур 15", "2024-05-20", "Газпром Арена", "Санкт-Петербург", 1, "3");
        
        insertSportsData("Федор", "Смолов", 34, "Россия", "Локомотив", "Москва", 1923, "2020-01-15",
            "Футбол", 1, null, "Чемпионат России по футболу 2024", "2024-03-01", "2024-12-15",
            "Тур 15", "2024-05-21", "РЖД Арена", "Москва", 2, "2");
        
        insertSportsData("Александр", "Головин", 28, "Россия", "ЦСКА", "Москва", 1911, "2012-06-01",
            "Футбол", 1, null, "Чемпионат России по футболу 2024", "2024-03-01", "2024-12-15",
            "Тур 15", "2024-05-20", "ВЭБ Арена", "Москва", 3, "1");
        
        insertSportsData("Даниил", "Медведев", 28, "Россия", "Теннис Москва", "Москва", 2005, "2015-03-01",
            "Теннис", 0, "Одиночный разряд", "Открытый чемпионат России по теннису 2024", "2024-10-05", "2024-10-12",
            "Финал", "2024-10-12", "Олимпийский", "Москва", 1, "100");
        
        insertSportsData("Андрей", "Рублев", 26, "Россия", "Теннис Москва", "Москва", 2005, "2016-04-15",
            "Теннис", 0, "Одиночный разряд", "Открытый чемпионат России по теннису 2024", "2024-10-05", "2024-10-12",
            "Финал", "2024-10-12", "Олимпийский", "Москва", 2, "85");
        
        insertSportsData("Александр", "Овечкин", 38, "Россия", "Динамо", "Москва", 1946, "2023-07-01",
            "Хоккей", 1, null, "Кубок России по хоккею 2024", "2024-01-15", "2024-04-15",
            "Финал", "2024-04-15", "ВТБ Арена", "Москва", 1, "25");
        
        insertSportsData("Георгий", "Кварацхелия", 23, "Грузия", "Динамо", "Тбилиси", 1925, "2019-01-10",
            "Футбол", 1, null, "Лига Европы 2024", "2024-09-15", "2024-12-20",
            "Групповой этап", "2024-09-20", "Борис Пайчадзе Арена", "Тбилиси", 1, "8");
    }
    
    public List<Map<String, Object>> getDenormalizedData() throws SQLException {
        List<Map<String, Object>> data = new ArrayList<>();
        
        try (Connection conn = DriverManager.getConnection(connectionString);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT * FROM SportsData")) {
            
            while (rs.next()) {
                Map<String, Object> row = new HashMap<>();
                row.put("athlete_first_name", rs.getString("athlete_first_name"));
                row.put("athlete_last_name", rs.getString("athlete_last_name"));
                row.put("athlete_age", rs.getInt("athlete_age"));
                row.put("athlete_country", rs.getString("athlete_country"));
                row.put("team_name", rs.getString("team_name"));
                row.put("team_city", rs.getString("team_city"));
                row.put("team_founded_year", rs.getInt("team_founded_year"));
                row.put("athlete_join_date", rs.getString("athlete_join_date"));
                row.put("sport_name", rs.getString("sport_name"));
                row.put("sport_is_team", rs.getInt("sport_is_team"));
                row.put("sport_discipline", rs.getString("sport_discipline"));
                row.put("competition_name", rs.getString("competition_name"));
                row.put("competition_start_date", rs.getString("competition_start_date"));
                row.put("competition_end_date", rs.getString("competition_end_date"));
                row.put("event_name", rs.getString("event_name"));
                row.put("event_date", rs.getString("event_date"));
                row.put("venue_name", rs.getString("venue_name"));
                row.put("venue_city", rs.getString("venue_city"));
                row.put("result_placement", rs.getInt("result_placement"));
                row.put("result_score", rs.getString("result_score"));
                data.add(row);
            }
        }
        
        return data;
    }
}

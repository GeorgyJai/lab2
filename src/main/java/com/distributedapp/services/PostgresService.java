package com.distributedapp.services;

import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class PostgresService {
    private final String connectionString;
    
    public PostgresService(String connectionString) {
        this.connectionString = connectionString;
    }
    
    public void initialize() throws SQLException {
        try (Connection conn = DriverManager.getConnection(connectionString);
             Statement stmt = conn.createStatement()) {
            
            // Table 1: athletes
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS athletes (
                    athlete_id SERIAL PRIMARY KEY,
                    first_name VARCHAR(100) NOT NULL,
                    last_name VARCHAR(100) NOT NULL,
                    age INTEGER NOT NULL,
                    country VARCHAR(100) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(first_name, last_name, country)
                )
                """);
            
            // Table 2: teams
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS teams (
                    team_id SERIAL PRIMARY KEY,
                    name VARCHAR(200) NOT NULL,
                    city VARCHAR(100) NOT NULL,
                    founded_year INTEGER NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(name, city)
                )
                """);
            
            // Table 3: sports
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sports (
                    sport_id SERIAL PRIMARY KEY,
                    name VARCHAR(200) UNIQUE NOT NULL,
                    is_team_sport BOOLEAN NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);
            
            // Table 4: disciplines
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS disciplines (
                    discipline_id SERIAL PRIMARY KEY,
                    sport_id INTEGER REFERENCES sports(sport_id) ON DELETE CASCADE,
                    name VARCHAR(200) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(sport_id, name)
                )
                """);
            
            // Table 5: venues
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS venues (
                    venue_id SERIAL PRIMARY KEY,
                    name VARCHAR(200) NOT NULL,
                    city VARCHAR(100) NOT NULL,
                    capacity INTEGER,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(name, city)
                )
                """);
            
            // Table 6: competitions
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS competitions (
                    competition_id SERIAL PRIMARY KEY,
                    discipline_id INTEGER REFERENCES disciplines(discipline_id) ON DELETE CASCADE,
                    name VARCHAR(200) NOT NULL,
                    start_date DATE NOT NULL,
                    end_date DATE,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(name, start_date)
                )
                """);
            
            // Table 7: competition_events
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS competition_events (
                    event_id SERIAL PRIMARY KEY,
                    competition_id INTEGER REFERENCES competitions(competition_id) ON DELETE CASCADE,
                    venue_id INTEGER REFERENCES venues(venue_id) ON DELETE CASCADE,
                    name VARCHAR(200),
                    event_date DATE NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(competition_id, event_date, venue_id)
                )
                """);
            
            // Table 8: team_memberships
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS team_memberships (
                    membership_id SERIAL PRIMARY KEY,
                    athlete_id INTEGER REFERENCES athletes(athlete_id) ON DELETE CASCADE,
                    team_id INTEGER REFERENCES teams(team_id) ON DELETE CASCADE,
                    join_date DATE NOT NULL,
                    leave_date DATE,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(athlete_id, team_id, join_date)
                )
                """);
            
            // Table 9: results
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS results (
                    result_id SERIAL PRIMARY KEY,
                    athlete_id INTEGER REFERENCES athletes(athlete_id) ON DELETE CASCADE,
                    event_id INTEGER REFERENCES competition_events(event_id) ON DELETE CASCADE,
                    placement INTEGER NOT NULL,
                    score VARCHAR(50) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(athlete_id, event_id)
                )
                """);
        }
    }
    
    public void clearAllTables() throws SQLException {
        try (Connection conn = DriverManager.getConnection(connectionString);
             Statement stmt = conn.createStatement()) {
            
            // Delete in reverse order of dependencies
            stmt.execute("DELETE FROM results");
            stmt.execute("DELETE FROM team_memberships");
            stmt.execute("DELETE FROM competition_events");
            stmt.execute("DELETE FROM competitions");
            stmt.execute("DELETE FROM venues");
            stmt.execute("DELETE FROM disciplines");
            stmt.execute("DELETE FROM sports");
            stmt.execute("DELETE FROM teams");
            stmt.execute("DELETE FROM athletes");
        }
    }
    
    public void saveNormalizedData(List<Map<String, Object>> denormalizedData) throws SQLException {
        try (Connection conn = DriverManager.getConnection(connectionString)) {
            conn.setAutoCommit(false);
            
            try {
                // Maps to store IDs
                Map<String, Integer> athleteMap = new HashMap<>();
                Map<String, Integer> teamMap = new HashMap<>();
                Map<String, Integer> sportMap = new HashMap<>();
                Map<String, Integer> disciplineMap = new HashMap<>();
                Map<String, Integer> venueMap = new HashMap<>();
                Map<String, Integer> competitionMap = new HashMap<>();
                Map<String, Integer> eventMap = new HashMap<>();
                
                // Process each row
                for (Map<String, Object> row : denormalizedData) {
                    // 1. Insert or get athlete
                    String athleteKey = getSafeString(row, "athlete_first_name") + "|" + 
                                       getSafeString(row, "athlete_last_name") + "|" + 
                                       getSafeString(row, "athlete_country");
                    
                    if (!athleteMap.containsKey(athleteKey)) {
                        String sql = """
                            INSERT INTO athletes (first_name, last_name, age, country)
                            VALUES (?, ?, ?, ?)
                            ON CONFLICT (first_name, last_name, country) DO UPDATE SET age = EXCLUDED.age
                            RETURNING athlete_id
                            """;
                        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                            pstmt.setString(1, getSafeString(row, "athlete_first_name"));
                            pstmt.setString(2, getSafeString(row, "athlete_last_name"));
                            pstmt.setInt(3, getSafeInt(row, "athlete_age"));
                            pstmt.setString(4, getSafeString(row, "athlete_country"));
                            ResultSet rs = pstmt.executeQuery();
                            if (rs.next()) {
                                athleteMap.put(athleteKey, rs.getInt(1));
                            }
                        }
                    }
                    
                    // 2. Insert or get team
                    String teamKey = getSafeString(row, "team_name") + "|" + getSafeString(row, "team_city");
                    
                    if (!teamMap.containsKey(teamKey)) {
                        String sql = """
                            INSERT INTO teams (name, city, founded_year)
                            VALUES (?, ?, ?)
                            ON CONFLICT (name, city) DO UPDATE SET founded_year = EXCLUDED.founded_year
                            RETURNING team_id
                            """;
                        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                            pstmt.setString(1, getSafeString(row, "team_name"));
                            pstmt.setString(2, getSafeString(row, "team_city"));
                            pstmt.setInt(3, getSafeInt(row, "team_founded_year"));
                            ResultSet rs = pstmt.executeQuery();
                            if (rs.next()) {
                                teamMap.put(teamKey, rs.getInt(1));
                            }
                        }
                    }
                    
                    // 3. Insert or get sport
                    String sportName = getSafeString(row, "sport_name");
                    
                    if (!sportMap.containsKey(sportName)) {
                        String sql = """
                            INSERT INTO sports (name, is_team_sport)
                            VALUES (?, ?)
                            ON CONFLICT (name) DO UPDATE SET is_team_sport = EXCLUDED.is_team_sport
                            RETURNING sport_id
                            """;
                        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                            pstmt.setString(1, sportName);
                            pstmt.setBoolean(2, getSafeInt(row, "sport_is_team") == 1);
                            ResultSet rs = pstmt.executeQuery();
                            if (rs.next()) {
                                sportMap.put(sportName, rs.getInt(1));
                            }
                        }
                    }
                    
                    // 4. Insert or get discipline
                    String disciplineName = getSafeString(row, "sport_discipline");
                    if (disciplineName == null || disciplineName.isEmpty()) {
                        disciplineName = "Общая";
                    }
                    String disciplineKey = sportName + "|" + disciplineName;
                    
                    if (!disciplineMap.containsKey(disciplineKey)) {
                        String sql = """
                            INSERT INTO disciplines (sport_id, name)
                            VALUES (?, ?)
                            ON CONFLICT (sport_id, name) DO UPDATE SET name = EXCLUDED.name
                            RETURNING discipline_id
                            """;
                        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                            pstmt.setInt(1, sportMap.get(sportName));
                            pstmt.setString(2, disciplineName);
                            ResultSet rs = pstmt.executeQuery();
                            if (rs.next()) {
                                disciplineMap.put(disciplineKey, rs.getInt(1));
                            }
                        }
                    }
                    
                    // 5. Insert or get venue
                    String venueKey = getSafeString(row, "venue_name") + "|" + getSafeString(row, "venue_city");
                    
                    if (!venueMap.containsKey(venueKey)) {
                        String sql = """
                            INSERT INTO venues (name, city, capacity)
                            VALUES (?, ?, ?)
                            ON CONFLICT (name, city) DO UPDATE SET name = EXCLUDED.name
                            RETURNING venue_id
                            """;
                        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                            pstmt.setString(1, getSafeString(row, "venue_name"));
                            pstmt.setString(2, getSafeString(row, "venue_city"));
                            pstmt.setObject(3, null); // capacity is NULL
                            ResultSet rs = pstmt.executeQuery();
                            if (rs.next()) {
                                venueMap.put(venueKey, rs.getInt(1));
                            }
                        }
                    }
                    
                    // 6. Insert or get competition
                    String competitionKey = getSafeString(row, "competition_name") + "|" + 
                                           getSafeString(row, "competition_start_date");
                    
                    if (!competitionMap.containsKey(competitionKey)) {
                        String sql = """
                            INSERT INTO competitions (discipline_id, name, start_date, end_date)
                            VALUES (?, ?, ?, ?)
                            ON CONFLICT (name, start_date) DO UPDATE SET name = EXCLUDED.name
                            RETURNING competition_id
                            """;
                        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                            pstmt.setInt(1, disciplineMap.get(disciplineKey));
                            pstmt.setString(2, getSafeString(row, "competition_name"));
                            pstmt.setDate(3, parseDate(getSafeString(row, "competition_start_date")));
                            String endDate = getSafeString(row, "competition_end_date");
                            if (endDate != null && !endDate.isEmpty()) {
                                pstmt.setDate(4, parseDate(endDate));
                            } else {
                                pstmt.setNull(4, java.sql.Types.DATE);
                            }
                            ResultSet rs = pstmt.executeQuery();
                            if (rs.next()) {
                                competitionMap.put(competitionKey, rs.getInt(1));
                            }
                        }
                    }
                    
                    // 7. Insert or get competition_event
                    String eventName = getSafeString(row, "event_name");
                    if (eventName == null || eventName.isEmpty()) {
                        eventName = "Основное событие";
                    }
                    String eventKey = competitionKey + "|" + getSafeString(row, "event_date") + "|" + venueKey;
                    
                    if (!eventMap.containsKey(eventKey)) {
                        String sql = """
                            INSERT INTO competition_events (competition_id, venue_id, name, event_date)
                            VALUES (?, ?, ?, ?)
                            ON CONFLICT (competition_id, event_date, venue_id) DO UPDATE SET name = EXCLUDED.name
                            RETURNING event_id
                            """;
                        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                            pstmt.setInt(1, competitionMap.get(competitionKey));
                            pstmt.setInt(2, venueMap.get(venueKey));
                            pstmt.setString(3, eventName);
                            pstmt.setDate(4, parseDate(getSafeString(row, "event_date")));
                            ResultSet rs = pstmt.executeQuery();
                            if (rs.next()) {
                                eventMap.put(eventKey, rs.getInt(1));
                            }
                        }
                    }
                    
                    // 8. Insert team_membership
                    String membershipKey = athleteKey + "|" + teamKey + "|" + getSafeString(row, "athlete_join_date");
                    String sql = """
                        INSERT INTO team_memberships (athlete_id, team_id, join_date, leave_date)
                        VALUES (?, ?, ?, ?)
                        ON CONFLICT (athlete_id, team_id, join_date) DO NOTHING
                        """;
                    try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                        pstmt.setInt(1, athleteMap.get(athleteKey));
                        pstmt.setInt(2, teamMap.get(teamKey));
                        pstmt.setDate(3, parseDate(getSafeString(row, "athlete_join_date")));
                        pstmt.setNull(4, java.sql.Types.DATE);
                        pstmt.executeUpdate();
                    }
                    
                    // 9. Insert result
                    sql = """
                        INSERT INTO results (athlete_id, event_id, placement, score)
                        VALUES (?, ?, ?, ?)
                        ON CONFLICT (athlete_id, event_id) DO UPDATE 
                        SET placement = EXCLUDED.placement, score = EXCLUDED.score
                        """;
                    try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                        pstmt.setInt(1, athleteMap.get(athleteKey));
                        pstmt.setInt(2, eventMap.get(eventKey));
                        pstmt.setInt(3, getSafeInt(row, "result_placement"));
                        pstmt.setString(4, getSafeString(row, "result_score"));
                        pstmt.executeUpdate();
                    }
                }
                
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }
    
    // Helper methods for safe value extraction
    private String getSafeString(Map<String, Object> data, String key) {
        Object value = data.get(key);
        if (value == null) return "";
        
        if (value instanceof JsonElement) {
            JsonElement jsonElement = (JsonElement) value;
            if (jsonElement.isJsonPrimitive()) {
                JsonPrimitive primitive = jsonElement.getAsJsonPrimitive();
                if (primitive.isString()) return primitive.getAsString();
                if (primitive.isNumber()) return String.valueOf(primitive.getAsDouble());
            }
            return jsonElement.toString();
        }
        
        return value.toString();
    }
    
    private int getSafeInt(Map<String, Object> data, String key) {
        Object value = data.get(key);
        if (value == null) return 0;
        
        try {
            if (value instanceof JsonElement) {
                JsonElement jsonElement = (JsonElement) value;
                if (jsonElement.isJsonPrimitive()) {
                    JsonPrimitive primitive = jsonElement.getAsJsonPrimitive();
                    if (primitive.isNumber()) return primitive.getAsInt();
                    if (primitive.isString()) {
                        return Integer.parseInt(primitive.getAsString());
                    }
                }
                return 0;
            }
            
            if (value instanceof Number) {
                return ((Number) value).intValue();
            }
            
            return Integer.parseInt(value.toString());
        } catch (Exception e) {
            return 0;
        }
    }
    
    private Date parseDate(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) {
            return null;
        }
        try {
            // Parse date in format yyyy-MM-dd
            return Date.valueOf(dateStr);
        } catch (Exception e) {
            return null;
        }
    }
}

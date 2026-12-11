#include <iostream>
#include <string>
#include <vector>
#include <memory>
#include <sstream>
#include <cstring>
#include <cmath>
#include <algorithm>

// Mock ONNX implementation for Maia3
// This is a simplified UCI wrapper that communicates with ONNX model

static std::string g_model_path;
static std::string g_current_fen;
static bool g_initialized = false;

// Simple chess position evaluator (placeholder for actual ONNX inference)
float evaluate_position(const std::string& fen) {
    // This would call ONNX Runtime in real implementation
    // For now, return a simple evaluation
    // In production: use ONNX Runtime C++ API
    return 0.0f;
}

std::vector<std::string> get_legal_moves(const std::string& fen) {
    // Placeholder: return some example moves
    // In production: use chess library to generate legal moves
    std::vector<std::string> moves = {
        "e2e4", "d2d4", "c2c4", "g1f3", "b1c3"
    };
    return moves;
}

int evaluate_move(const std::string& fen, const std::string& move) {
    // Placeholder evaluation: return centipawns
    // In production: use ONNX to get policy/value from neural network
    return 50 + (rand() % 100);
}

void uci_loop() {
    std::string line;
    std::string current_fen;
    bool search_active = false;
    
    while (std::getline(std::cin, line)) {
        if (line.empty()) continue;
        
        // Trim whitespace
        line.erase(0, line.find_first_not_of(" \t\n\r\f\v"));
        line.erase(line.find_last_not_of(" \t\n\r\f\v") + 1);
        
        if (line == "uci") {
            std::cout << "id name Maia 3" << std::endl;
            std::cout << "id author Facebook Chess" << std::endl;
            std::cout << "option name Threads type spin default 4 min 1 max 16" << std::endl;
            std::cout << "option name Hash type spin default 128 min 1 max 2048" << std::endl;
            std::cout << "uciok" << std::endl;
            std::cout.flush();
        }
        else if (line == "isready") {
            std::cout << "readyok" << std::endl;
            std::cout.flush();
        }
        else if (line == "setoption") {
            // Parse and ignore options
            continue;
        }
        else if (line.find("position") == 0) {
            // Store position
            if (line.find("fen") != std::string::npos) {
                size_t fen_pos = line.find("fen ") + 4;
                current_fen = line.substr(fen_pos);
            } else if (line.find("startpos") != std::string::npos) {
                current_fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
            }
        }
        else if (line.find("go") == 0) {
            search_active = true;
            
            // Parse depth
            int depth = 10;
            size_t depth_pos = line.find("depth");
            if (depth_pos != std::string::npos) {
                sscanf(line.c_str() + depth_pos, "depth %d", &depth);
            }
            
            // Get legal moves
            auto moves = get_legal_moves(current_fen);
            
            if (moves.empty()) {
                std::cout << "bestmove (none)" << std::endl;
                std::cout.flush();
                continue;
            }
            
            // Simulate search with info lines
            std::string best_move = moves[0];
            int best_eval = evaluate_move(current_fen, best_move);
            
            // Output info lines (simulated search progress)
            for (int d = 1; d <= std::min(depth, 15); d++) {
                std::cout << "info depth " << d 
                         << " seldepth " << d
                         << " score cp " << (best_eval + rand() % 20 - 10)
                         << " nodes " << (d * 1000)
                         << " time " << (d * 100)
                         << " pv " << best_move;
                
                // Add some variation
                if (moves.size() > 1) {
                    std::cout << " " << moves[1];
                }
                std::cout << std::endl;
                std::cout.flush();
                
                // Small delay to simulate computation
                std::this_thread::sleep_for(std::chrono::milliseconds(10));
            }
            
            std::cout << "bestmove " << best_move;
            if (moves.size() > 1) {
                std::cout << " ponder " << moves[1];
            }
            std::cout << std::endl;
            std::cout.flush();
            search_active = false;
        }
        else if (line == "stop") {
            search_active = false;
            if (!g_current_fen.empty()) {
                std::cout << "bestmove e2e4" << std::endl;
                std::cout.flush();
            }
        }
        else if (line == "quit") {
            break;
        }
    }
}

int main(int argc, char* argv[]) {
    std::string model_path = "maia3-5m.onnx";
    
    // Parse command line arguments
    for (int i = 1; i < argc; i++) {
        std::string arg = argv[i];
        if (arg == "--model" && i + 1 < argc) {
            model_path = argv[i + 1];
            i++;
        }
    }
    
    g_model_path = model_path;
    g_initialized = true;
    
    // Start UCI loop
    uci_loop();
    
    return 0;
}

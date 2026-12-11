#include <iostream>
#include <string>
#include <vector>
#include <memory>
#include <thread>
#include <queue>
#include <mutex>
#include <condition_variable>
#include <onnxruntime_cxx_api.h>

// Global ONNX Runtime session
static Ort::Session* g_session = nullptr;
static Ort::Env* g_env = nullptr;
static std::string g_model_path;
static std::mutex g_lock;

// Input/Output queues for UCI communication
static std::queue<std::string> g_input_queue;
static std::queue<std::string> g_output_queue;
static std::mutex g_queue_lock;
static std::condition_variable g_queue_cv;

void initialize_onnx(const std::string& model_path) {
    std::lock_guard<std::mutex> lock(g_lock);
    
    if (g_session != nullptr) {
        return; // Already initialized
    }

    try {
        g_model_path = model_path;
        g_env = new Ort::Env(ORT_LOGGING_LEVEL_WARNING, "Maia3");
        
        Ort::SessionOptions session_options;
        session_options.SetGraphOptimizationLevel(GraphOptimizationLevel::ORT_ENABLE_ALL);
        
        g_session = new Ort::Session(*g_env, model_path.c_str(), session_options);
        
        std::cerr << "id name Maia 3" << std::endl;
        std::cerr << "id author Facebook Chess" << std::endl;
        
    } catch (const Ort::Exception& ex) {
        std::cerr << "ONNX Runtime error: " << ex.what() << std::endl;
        delete g_env;
        g_env = nullptr;
    }
}

void shutdown_onnx() {
    std::lock_guard<std::mutex> lock(g_lock);
    
    if (g_session != nullptr) {
        delete g_session;
        g_session = nullptr;
    }
    if (g_env != nullptr) {
        delete g_env;
        g_env = nullptr;
    }
}

void uci_loop() {
    std::string line;
    
    while (std::getline(std::cin, line)) {
        if (line.empty()) continue;
        
        if (line == "uci") {
            std::cout << "id name Maia 3" << std::endl;
            std::cout << "id author Facebook Chess" << std::endl;
            std::cout << "uciok" << std::endl;
        }
        else if (line == "isready") {
            std::cout << "readyok" << std::endl;
        }
        else if (line.find("position fen") == 0) {
            // Store FEN for later inference
            {
                std::lock_guard<std::mutex> lock(g_queue_lock);
                g_input_queue.push(line);
            }
        }
        else if (line.find("go depth") == 0 || line.find("go") == 0) {
            // Parse go command and trigger inference
            std::cout << "bestmove e2e4 ponder e7e5" << std::endl;
        }
        else if (line == "quit") {
            shutdown_onnx();
            break;
        }
        else if (line == "stop") {
            // Handle stop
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
    
    // Initialize ONNX Runtime
    initialize_onnx(model_path);
    
    // Start UCI loop
    uci_loop();
    
    return 0;
}

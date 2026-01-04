# Purpose

設計一個電商轉盤抽獎功能，3種獎品各有N種數量且每個獎品的中獎機率不同，與銘謝惠顧合起來機率為100%，可有同時多次抽獎的機會並包含防止重複抽獎與獎品超抽的情況。

*## Basic Requirements

1. 功能
   1. 獎品設定：
      - 多種獎品且可*設定獎品數量（庫存）與對應中獎機率
      - “銘謝惠顧”作為無獎品選項，與各獎品機率總和為 100%。
      - 獎品內容（名稱、數量、機率等）需可透過動態配置修改
   2. 抽獎模式：
      - 支援單次抽獎與多次連續抽獎
      - 不同抽獎活動可設定各自的抽獎次數上限
   3. 風控機制：
      - 同一使用者不可超出其允許的抽獎次數
      - 防止獎品超過庫存被抽取
2. 架構
   1. 採用高可用且可水平擴展的分散式架構，支援快速橫向擴充。
   2. 在高併發場景下，須確保事務一致性
   3. 資料來源（DataSource）、連線池參數等須可依環境變數切換，支援多環境部署
3. 設計
   1. 前後端分離，後端採用 RESTful API 風格，並提供清晰的路由與參數說明
   2. API 支援身份驗證與權限分級
   3. 完整的錯誤流程處理與輸入驗證
   4. API 說明文件
   5. Table Schema (DDL + DML or ER Model 等可呈現設計的方式)
4. 測試
   1. 撰寫單元測試，模擬各種機率分布、邊界條件與錯誤場景

# Design

## Service Architecture

```mermaid
graph TD
    User((User/Client)) --> IGW[Ingress Controller]

    subgraph K8s_Cluster [Kubernetes Cluster]

        subgraph Control_Plane [Control Plane]
            API[API Server]
            ETCD[(etcd - State)]
            SCH[Scheduler]
            CM[Controller Manager]
        end
        
        IGW --> SvcA[Service A - Load Balancer]
        IGW --> SvcB[Service B - Load Balancer]

        SvcA --> PodA1[Pod: Lottery Service]
        SvcB --> PodB1[Pod: Authentication Service]
        subgraph Node_1 [Worker Node 1]
            PodA1
            PodB1
        end

        SvcA --> PodA2[Pod: Lottery Service]
        SvcB --> PodB2[Pod: Authentication Service]
        subgraph Node_2 [Worker Node 2]
            PodA2
            PodB2
        end
    end

    subgraph Data_Store [Data Store]
        DB[(External Database/Cloud)]
        Memory_Cache[(Redis)]
    end
    PodA1 --> Data_Store
    PodB1 --> Data_Store
    PodA2 --> Data_Store
    PodB2 --> Data_Store
```

## Business Logic

```mermaid
graph LR
    User((User/Client)) --> API_Service[API Service]
    API_Service --> Auth_Service[Authentication Service]
    
    subgraph HTTP_Server [HTTP Server]
        API_Service --> Lottery_Service[Lottery Service]
        API_Service --> Draw_Record_Service[Draw Record Service]
    end

   Auth_Service --> DB[(External Database/Cloud)]
   Lottery_Service --> DB[(External Database/Cloud)]
   Lottery_Service --> Cache[(External Memory Cache)]
   Draw_Record_Service --> DB[(External Database/Cloud)]
```

## Data Schema

### Database

```mermaid
erDiagram
    User {
        string id PK "UUID"
        string account UK "login account"
        string password "Hashed password"
        string role
    }
    Lottery {
        string id PK "UUID"
        string name
        int max_draws_per_user "Max draws allowed per user"
        timestamp start_at
        timestamp end_at
    }
    Prize {
        string id PK "UUID"
        string lottery_id FK
        string name
        int quota "Initial quota"
        int redemption "Number of winning prize"
        int weight "Winning probability"
    }
    DrawRecord {
        string id PK "UUID"
        string user_id FK
        string lottery_id FK
        string prize_id FK "The prize won"
        timestamp created_at
    }
    
    Lottery ||--o{ Prize : has
    User ||--o{ DrawRecord: initiates
    Lottery ||--o{ DrawRecord: has_history
    Prize ||--o{ DrawRecord: is_won
```

### Memory Cache
```redis
Key: prize:quota:<prize_id>
Type: String
Value: <current_quota>

Key: user:draws:<user_id>:<lottery_id>
Type: String
Value: <draw_count>

```

## Workflows

1. Create New Lottery Event: Add a new event including the name, maximum draw attempts per person, and the start/end date and times.
   1. Once created, store the event ID, draw limits, and the start/end date and times in the cache.
2. Add Prizes: Set up prize details, including prize names, quantities, and winning probabilities.
   1. The total probabilities of winning for all prizes must not exceed 100%.
   2. The difference between the sum of probabilities and 100% is treated as the "no-prize" (losing) probability.
   3. Store prize ID and quantities in the cache to track and calculate distribution during the draw process.
3. Date and Time Validation: Drawing is disabled if the activity has not yet started or has already expired.
4. Drawing Process: When the event is ongoing, winning a prize triggers a quantity deduction from the cache. Winning records are then written back to the database asynchronously via a queue.

- Notes:
  - Cache
    - Performance: Caching is used to prevent high-volume database queries from degrading system performance.
    - Concurrency: Using Lua scripts or distributed locks alongside the cache ensures data consistency during high-concurrency requests.
  - Queue
    - Write Optimization: Since most databases are optimized for "read-heavy, write-light" workloads, a queue is used for asynchronous database writes. This prevents database write latency from impacting overall system performance during peak traffic periods.

## Use cases

- Create Lottery Event
  - Only for system administrators.
  - The parameters must follow
    - `max_draws_per_user` must be a positive integer.
    - `start_at` can not be later than `end_at`.
    - `start_at` and `end_at` can not be earlier than the current date.
- Modify Created Lottery Event
    - Only for system administrators.
    - The parameters must follow
      - `max_draws_per_user` must be a positive integer.
      - `start_at` can not be later than `end_at`.
      - `start_at` and `end_at` can not be earlier than the current date.
- Delete Created Lottery Event
    - Only for system administrators.
- Add Prize of Lottery Event
    - Only for system administrators.
    - The parameters must follow
      - `quota` and `weight` must be positive integers.
      - when adding or modifying prizes, service have to check that the `weight` of all prizes in the lottery event does not exceed 100.
- Modify Created Prize of Lottery Event
    - Only for system administrators.
    - The parameters must follow
        - `quota` and `weight` must be positive integers.
        - when adding or modifying prizes, service have to check that the `weight` of all prizes in the lottery event does not exceed 100.
- Delete Created Prize of Lottery Event
    - Only for system administrators.
- Lottery Draw
  - For general users
  - can not exceed the value of `max_draws_per_user` that Lottery Event set.
  - to use Lua script for decreasing the quota of the prize if won and increasing the number of times users drawn.
  - put draw result into a queue and other daemon service will take results from the queue to persist to database.

## API

- Authentication Service
  - token validation
    ```java
    public User validateToken(String token, String token_type_hint) {
        // validate JWT by private key
    }
    ```

- **Get All Lottery Events**
  - Permission: Admin
  - Path: /api/{version}/lotteries
  - Method: GET
  - Request: _No Content_
  - Response:
    - 200
      ```json
      [
        {
          "id": "a62fb66e-3bb1-40ce-8d8e-a17b064bd194",
          "name": "Lottery Name",
          "max_draws_per_user": 3,
          "start_at": 1764518400,
          "end_at": 1767196800
        }
      ]
      ```
- **Create Lottery Event**
  - Permission: Admin
  - Path: /api/{version}/lotteries
  - Method: POST
  - Request:
    ```json
    {
      "name": "Lottery Name",
      "max_draws_per_user": 1,
      "start_at": 1767196800,  // Unix timestamp in seconds
      "end_at": 1769788800
    }
    ```
  - Response:
    - 201
      ```json
      {
        "id": "bcd09245-9fc2-4239-b617-3a4fff48f441",
        "name": "Lottery Name",
        "max_draws_per_user": 1,
        "start_at": 1767196800,  // Unix timestamp in seconds
        "end_at": 1767283200
      }
      ```
- **Modify Lottery Event**
  - Permission: Admin
  - Path: /api/{version}/lotteries/{lottery_id}
  - Method: PUT
  - Request:
    ```json
    {
      "name": "Lottery Name",
      "max_draws_per_user": 5,
      "start_at": 1767196800,  // Unix timestamp in seconds
      "end_at": 1769788800
    }
    ```
  - Response:
    - 200
      ```json
      {
        "id": "bcd09245-9fc2-4239-b617-3a4fff48f441",
        "name": "Lottery Name",
        "max_draws_per_user": 5,
        "start_at": 1767196800,  // Unix timestamp in seconds
        "end_at": 1767283200
      }
      ```

- **Delete Lottery Event**
  - Permission: Admin
  - Path: /api/{version}/lotteries/{lottery_id}
  - Method: DELETE
  - Request: _No Content_
  - Response:
    - 200: _No Content_

- **Get Prizes of Lottery Event**
  - Permission: Admin
  - Path: /api/{version}/lotteries/{lottery_id}/prizes
  - Method: GET
  - Request: _No Content_
  - Response:
    - 200
      ```json
      [
        {
          "id": "",
          "name": "",
          "quota": 0,
          "weight": 0
        }
      ]
      ```
- **Add New Prize**
  - Permission: Admin
  - Path: /api/{version}/lotteries/{lottery_id}/prizes
  - Method: POST
  - Request:
    ```json
    {
      "name": "",
      "quota": 0,
      "weight": 0
    }
    ```
  - Response:
    - 201
      ```json
      {
        "id": "",
        "name": "",
        "quota": 0,
        "weight": 0
      }
      ```
- **Modify Prize**
  - Permission: Admin
  - Path: /api/{version}/lotteries/{lottery_id}/prizes/{prize_id}
  - Method: POST
  - Request:
    ```json
    {
      "name": "",
      "quota": 0,
      "weight": 0
    }
    ```
  - Response:
    - 200
      ```json
      {
        "id": "",
        "name": "",
        "quota": 0,
        "weight": 0
      }
      ```
- **Remove Prize**
  - Permission: Admin
  - Path: /api/{version}/lotteries/{lottery_id}/prizes/{prize_id}
  - Method: DELETE
  - Request: _No Content_
  - Response:
      - 200: _No Content_

- **Lottery Draw**
  - Permission: User
  - Path: /api/{version}/lotteries/{lottery_id}/draw
  - Method: POST
  - Request: _No Content_
  - Response:
    - 200
      ```json
      {
        "prize_name": "no_prize",
        "prize_id": null,
        "is_win": false
      }
      ```
## Test Cases

This section outlines the unit tests for the `LotteryService`, covering success, boundary, and error conditions for each function except `draw`.

### Lottery Event Management

- **`createEvent`**
  - **Success**: Successfully creates a new lottery event with valid parameters.
  - **Error - Invalid `maxDraws`**: Throws `IllegalArgumentException` if `maxDraws` is zero or negative.
  - **Error - Invalid Dates**: Throws `IllegalArgumentException` for the following conditions:
    - `startAt` is after `endAt`.
    - `startAt` is in the past.
    - `endAt` is in the past.

- **`getEvents`**
  - **Success**: Successfully retrieves a list of all lottery events.

- **`modifyEvent`**
  - **Success**: Successfully modifies an existing lottery event.
  - **Error - Not Found**: Throws `IllegalArgumentException` if the specified event ID does not exist.

- **`deleteEvent`**
  - **Success**: Successfully deletes a lottery event and removes it from the cache.

### Prize Management

- **`addPrize`**
  - **Success**: Successfully adds a new prize to an existing lottery event.
  - **Error - Event Not Found**: Throws `IllegalArgumentException` if the specified event ID does not exist.
  - **Error - Weight Exceeded**: Throws `IllegalArgumentException` if adding the new prize causes the total weight of all prizes for the event to exceed 100.

- **`getPrizes`**
  - **Success**: Successfully retrieves the list of prizes for a given lottery event.

- **`modifyPrize`**
  - **Success**: Successfully modifies an existing prize.
  - **Error - Prize Not Found**: Throws `IllegalArgumentException` if the specified prize ID does not exist.
  - **Error - Wrong Event**: Throws `IllegalArgumentException` if the prize does not belong to the specified lottery event.
  - **Error - Weight Exceeded**: Throws `IllegalArgumentException` if modifying the prize's weight causes the total weight of all prizes for the event to exceed 100.

- **`removePrize`**
  - **Success**: Successfully removes a prize from an event and its corresponding cache entry.

### Lottery Draw Logic

- **`testProbabilityDistribution`**
  - **Purpose**: Verifies that the lottery draw mechanism respects the defined probability weights for prizes.
  - **Method**: Simulates 1000 draw attempts with a set of prizes having specific weights (e.g., 20%, 30%, 50%).
  - **Validation**: Asserts that the distribution of winning results for each prize falls within an acceptable tolerance range (e.g., ±10%) of the expected probability.

- **`testConcurrentDraw`**
  - **Purpose**: Ensures the lottery service handles concurrent draw requests correctly without data inconsistency or race conditions.
  - **Method**: Uses a thread pool to simulate multiple users (e.g., 100 threads) attempting to draw simultaneously.
  - **Validation**: Verifies that the underlying Redis operations (Lua scripts) are executed the expected number of times and that no exceptions occur during concurrent execution.


## How to run

### Run unit tests
```shell
mvn test
```

### Run the application in the local

**Since this application requires to use authorization server and Redis, please config your own in the _application.properties_ before to run it.**
```shell
mvn spring-boot:run
```

### Run by docker

1. Build docker image
```shell
docker build -t lottery-service .
```

2. Run docker container
```shell
docker-compose up -d
```